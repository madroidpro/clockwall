# ClockWall for Android: architecture (draft for review)

Status: **proposal, nothing built yet.** This document is for review before any code is written.

ClockWall for Android brings the wall clock from `ClockWall/clock-wall.html` to Android tablets as a native app. It keeps the same features, the same calendar and to-do conventions, and the same security model, and adds what Android does better: smooth animation, instant battery updates, start on boot, and a real kiosk mode.

## 1. Decisions so far

| Topic | Decision |
|---|---|
| Approach | Kotlin Multiplatform: a shared core (`shared`) with an Android app (`androidApp`) in Jetpack Compose |
| Minimum Android | **minSdk 24** (Android 7.0), matching the current AndroidX default, so every library stays on current releases. (Planned as 23; Compose 1.13, core 1.20, DataStore 1.3 and WorkManager 2.12 all moved to 24.) |
| Orientation | Landscape only, for now |
| Repo | Same repo as the web version, in `android/` |
| Modes | **App**, **Home screen** (launcher) and **Kiosk** (lock task), chosen by the user in setup and Settings. Plus an optional **screen saver** |
| Backend | None. The tablet fetches everything itself, outbound HTTPS only |
| Distribution | **GitHub Releases** now, with the build set up so a Play Store version can be added later |
| Photos | **Rotate the photos in a folder on the tablet** in the first version. Immich or Google Photos come later |
| Portrait | Planned later. The first version is landscape only |

## 2. Repository layout

```
clockwall/
├─ ClockWall/                  web version (Surface RT, any Windows)
├─ android/
│  ├─ ARCHITECTURE.md          this file
│  ├─ settings.gradle.kts
│  ├─ gradle/libs.versions.toml
│  ├─ shared/                  Kotlin Multiplatform module
│  │  ├─ src/commonMain/       all logic, no Android imports
│  │  ├─ src/commonTest/       unit tests, shared fixtures with the web version
│  │  └─ src/androidMain/      platform pieces: HTTP engine, secure storage, files
│  ├─ androidApp/              the Android app (Compose UI, workers, kiosk)
│  └─ setup-qr/index.html      offline page that turns your settings into a QR code
├─ docs/
├─ README.md
└─ AGENTS.md
```

## 3. The shared module (`shared/commonMain`)

Pure Kotlin, so it's testable on the JVM and reusable later for iOS, desktop or web.

| Package | Responsibility | Ported from `clock-wall.html` |
|---|---|---|
| `calendar` | Fetch the secret iCal link. Parse VEVENT, RRULE (daily/weekly/monthly/yearly), EXDATE, RECURRENCE-ID, VTIMEZONE and all-day events. Expand to a 7-day window plus a countdown window | `ICAL.expand`, `cleanTitles` |
| `events` | "What to show" rules: `nextEvent` (in progress, then later today, then all-day today, then upcoming), countdowns (`*` titles or all-day), the week grouping, and the month view (`Month`, expanded on demand from the whole calendar files in `CalendarSource`) | `nextEvent`, `nextKicker`, `firstCountdown`, `buildWeek`, `buildMonth`, `expandRange` |
| `todo` | Detect To-do events, parse items (`*`, `-`, `•`, inline `* a * b`, Google's HTML), merge, and apply ticks (hidden 24 h after ticking, forgotten when an item is removed) | `isTodoTitle`, `todoItems`, `todoState` |
| `weather` | Open-Meteo forecast: current, hourly, daily, sunrise and sunset. Rain alert wording | `rainAlert`, `shortRain`, `wmo` |
| `air` | Open-Meteo PM2.5/PM10, converted to the Indian CPCB AQI on 24-hour averages | `airQuality`, `subIndex`, `AQ_CATS` |
| `sky` | Sunrise and sunset fallback computed offline, moon phase, sky colour keyframes, sun and moon path per layout | `lightState`, `moonPhase`, `SKY`, `ARCS` |
| `repo` | Staleness rules (calendar and weather every 14 min, air hourly), caching, and "data too old to show" rules | `update-calendar.ps1`, `Is-Due` |
| `people` | Colour per person: merge the family calendar and each person's, so an event in several shows once with everyone in `Event.who`; "Alex: …" titles; the 8-colour palette and initials. `CalendarData.from(family, people, names, matchNames, …)` in `events` uses it | `mergePeople`, `namePrefix`, `peopleColors`, `initialOf` |
| `model` | Plain data classes: `Event`, `DayForecast`, `Hour`, `AirQuality`, `TodoItem`, `WallState` | — |

Libraries: Ktor client, kotlinx.serialization, kotlinx-datetime and coroutines. No iCal library: the parser is ported, about 300 lines, so behaviour matches the web version exactly and stays small.

**Keeping both versions identical:** the test calendars used for the web version (recurring events, To-do descriptions in plain text, HTML and inline form, countdowns) move to `shared/src/commonTest/resources`, and both versions are checked against the same expected results.

## 4. The Android app (`androidApp`)

```
               ┌──────────── WorkManager ────────────┐
               │ SyncWorker (every 15 min, on boot,  │
               │ on "Sync") → shared repo → cache    │
               └──────────────────┬──────────────────┘
                                  │ files in app storage
BatteryReceiver ──┐               ▼
Minute ticker ────┼──────► WallViewModel ──► WallState (StateFlow)
Settings (DataStore) ─┘          │
                                 ▼
               Compose UI: layouts A–H, scenes, overlays
               (week view, to-do list, weather view), Settings
```

- **One state object.** `WallViewModel` combines the cached data, settings, battery and a minute ticker into a single `WallState`. Every layout is a pure composable of that state, which makes screenshot tests straightforward.
- **Sync.**
  - `SyncWorker` runs every 15 minutes, the WorkManager minimum, and applies the same per-source staleness rules as the PowerShell updater.
  - While the wall is on screen, the ViewModel also refreshes on the same schedule, so it never waits on WorkManager's timing.
  - **Sync** in the week view and **Update now** in Settings force a refresh.
- **Battery.** `ACTION_BATTERY_CHANGED` updates the badge the moment the level or charging state changes. No polling.
- **Scenes.** Drawn with Compose `Canvas` from the same keyframes, redrawn every 5 minutes with a crossfade. The sun and moon follow the per-layout paths, so they stay clear of the clock and panels.
- **Sizing.** The web version sizes everything in `vw`. Here a `WallMetrics` helper turns "percent of screen width" into dp, and the layouts are checked on both 16:9 and 16:10 screens.
- **Overlays.** Week view, to-do list and weather view are full-screen overlays. They close on Back, on a tap outside, or after 30 seconds.
- **Photos.**
  - **First version:** the user picks a folder once in Settings, using Android's folder picker (Storage Access Framework). The app keeps read access to that folder only, so no broad storage permission is needed. It rotates the pictures at the chosen interval, with the same crossfade as the scenes, and picks up new pictures added to the folder automatically. Pictures are scaled down on load, so large camera photos don't run an old tablet out of memory.
  - **When there are no photos:** the built-in scenes that follow the sun, as on the Surface.
  - **Later: Immich.** Use the push pattern: the laptop publishes, the tablet only reads. No Immich login on the tablet.
  - **Later: Google Photos.** Google has restricted what its Photos API lets third-party apps read from a user's library, so this would most likely use Google's photo picker, where the user chooses the photos, not a whole album synced automatically. Check the current API rules before designing it.
  - The photo source sits behind a `PhotoSource` interface, so these can be added without touching the display code.
- **Tools: the kitchen timer.** The one feature the web version doesn't have, agreed as an Android-only extra. It sits on top of the wall and never changes a layout. Designs: `docs/designs/Timer*.dc.html` (the corner chip, option 3A, was chosen).
  - **Starting it:** a tap on the wall shows **Timer** beside **Settings**, in every mode, Kiosk included (no PIN). Presets (1, 3, 5, 10, 15, 30 min) start at once; + and − buttons set any time up to 99:55, and the last one is remembered.
  - **While it runs:** a chip with a draining ring and the time left sits in a spot kept free for it on each layout (`timerSpot`), clear of the clock, date, weather, panels and the sun and moon's path (checked in `SunPathTest`). Layout H has no such spot, so there the sun can pass behind the chip. Tapping the chip opens a full view with +1 min, Pause/Resume and Cancel. The last 10 seconds are amber.
  - **Time's up:** a full-screen alert over the wall, overlays, Settings and the screen saver, with a soft two-note chime every 2 seconds for a minute, then quiet until dismissed. The chime is generated in code (no sound file) and played as an alarm, so it follows the alarm volume, not the media volume. No permission is needed.
  - **State:** `tools/TimerController`, one per process in `AppGraph`, timed with `SystemClock.elapsedRealtime` so clock changes don't affect it. Saved in its own small DataStore, so it carries on if the app is closed or updated, and shows Time's up if it went off meanwhile. A reboot drops it.
  - **Limit:** it chimes while ClockWall's process is running, which in Home screen and Kiosk mode is always. In App mode, if you leave the app and Android stops it, the timer shows Time's up when you come back instead of chiming. Ringing from the background would need a notification and an exact-alarm permission, which the app avoids.

- **Healthcare: the medicine schedule.** The second agreed Android-only extra. Designs: `docs/designs/Med*.dc.html` (on the wall it's called Healthcare: the tap-bar button, the page's title and the reminder's button; Settings and the wizard say "Medicines").
  - **Rules** (`shared/.../health/Health.kt`, pure, tested in `HealthTest`): a medicine has who, name, dose, times (minutes after midnight), food, days (every day, some weekdays, every other day), a start and an optional last day, and an optional supply. Each dose has a stable key (`med|<id>|<date>|<minute>`, or `cal|<title>|<start>`), so ticks (taken or skipped) survive restarts. An unticked dose is *due* for 2 hours, then *missed*. Ticks are kept for 30 days. Ticking a dose taken uses up its amount from the supply; *Running low* shows 3 days before it runs out.
  - **From the calendar:** an event whose title starts with 💊 is a dose. The name after 💊 (`Sam:`, matched like the people's names) or the person's own calendar says whose it is, the rest is split into medicine and dose, and "before/with/after food" in the description is read. These events leave the strip, the week view and the countdowns (a setting turns this off); the month view still lists them. Editing them happens on the phone. From the first sync, each one in the coming week shows in *All medicines* with its next dose, and the wall card and Today tab show the next dose when there's none today, so a course that starts on Tuesday isn't invisible until then.
  - **On the wall:** a card with the due, missed or next dose sits in the timer chip's spot (`timerSpot`), checked clear of the clock, date, weather and panels on every layout in `HealthScreens`; a running timer takes the spot first. The tap bar has **Healthcare** beside Timer and Settings.
  - **Reminder:** when a dose comes due, `WallViewModel` raises the reminder card and plays the timer's chime once (`AppGraph.healthChime`). *Remind me in 10 minutes* brings it back if the dose is still due; the card closes by itself after 2 minutes. Like the timer, it only rings while ClockWall's process runs: no notifications or exact alarms.
  - **Storage:** `data/HealthStore.kt`, its own DataStore, parsed defensively (bad entries dropped), excluded from backups. Kiosk: ticking is open to all, adding or changing medicines asks for the PIN (`KioskDialog.PinThen`).
- **Light and dark pages** (`ui/theme/Theme.kt`). A `Palette` holds every colour the pages use, in `Palettes.Dark` (the original look, kept pixel-identical) and `Palettes.Light` (docs/designs/Light*.dc.html). It travels on `Wall` (`LocalWall`), so `WallColors.x`, the kit's `C.x` and `Wall.text()`'s default colour follow whichever is in force. `WallScreen` always builds its `Wall` with the dark palette; `PageColors {}` switches its overlays, cards and timer screens to the pages' look, `LocalPageColors`, which `MainActivity` sets at the root from `pagePalette(appearance, hour, nightFrom, nightTo, previewNight, systemDark)` (setting `appearance`: auto, system, light or dark). Tested in `LightTest` (the choices, light screenshots, and the wall unchanged under either look).
- **Meal plan.** The third agreed Android-only extra. Designs: `docs/designs/Meal*.dc.html`.
  - **Rules** (`shared/.../meals/Meals.kt`, pure, tested in `MealsTest`): an `Entry` puts a `Meal` in a slot (breakfast, lunch, dinner, snacks) for one date or every week on a weekday. A meal is a dish, leftovers (naming the dish), takeaway, eating out or no meal, with who's out and a note. For each day and slot the day's own meal wins, then a 🍽 calendar event, then the every-week repeat. `next` gives the wall's meal (breakfast until 10, lunch until 14, dinner until 21, then tomorrow's breakfast). `favourites` counts dishes, most used first (those had at the same meal first in the picker). `copyLastWeek` and `fillGaps` only fill empty meals; Fill the gaps keeps a dish at least 4 days from itself and off the same day last week, only from today on, and breakfast only from breakfast dishes. Days older than 8 weeks are pruned; repeats stay.
  - **From the calendar:** a title starting with 🍽; `Breakfast:`, `Lunch:`, `Dinner:` or `Snacks:` says which meal, else a timed event goes by its hour and an all-day one is dinner. "Name is out" lines in the description mark people out. These events leave the strip, week view and countdowns (a setting turns this off); the page reads any week's from `CalendarSource`.
  - **On the wall:** layout A's event strip leads with a *Dinner tonight* card (it takes an event's place); the other layouts use the timer chip's spot when neither a timer nor a dose needs it, checked clear of the clock, date, weather and panels in `MealScreens`. The tap bar has **Meals**.
  - **Plates and food balance** (`shared/.../meals/Food.kt`, tested in `FoodTest`): a meal's dish text is a plate, its items comma-separated ("Rice, sambar, rasam"); one-dish meals are plates of one. `FoodGroup` follows ICMR-NIN's My Plate with greens and millets apart. `Food.guess` reads a name against a word list in Tamil, Kannada, Telugu, Malayalam and Hindi (whole words and word starts only) for its groups and its `Part` of the plate; a dish the household confirmed (`Dish.groups`) beats the guess. `Balance.of` counts the planned days and meals and marks groups as light (greens or vegetables on fewer than 4 planned days, fruit fewer than 3 times, dal/egg at under half the meals), which Fill the gaps leans towards. `Cuisine` (South Indian, North Indian, General) picks the picker's starter items, from the wall's location unless Settings says otherwise. Groups only, never grams.
  - **Storage:** `data/MealStore.kt`, its own DataStore (`meals`), one JSON document parsed defensively, excluded from backups. Kiosk: anyone can change the plan unless Settings → *Meals* turns that off (then the PIN).

## 5. Display modes

The user picks a mode during setup, and can change it in **Settings → Display mode**.

| Mode | How it works | Needs |
|---|---|---|
| **App** | A normal app you open | Nothing |
| **Home screen** | ClockWall becomes the tablet's home app. Home returns to it, and it comes back on reboot and after crashes | One tap in Android's home-app chooser |
| **Kiosk** | Lock task mode: nothing else can open, and the system bars and lock screen are off | ClockWall set as **device owner**, once, through adb on a tablet with no accounts |
| Screen saver (optional) | ClockWall shows whenever the tablet is charging or docked | Android Settings → Display → Screen saver |

**Home screen mode**
- The home-screen entry is an `activity-alias` with the HOME category. It's **disabled by default**, so ClockWall only appears in the chooser after the user turns it on. This avoids a surprise launcher prompt after install.
- Settings then opens Android's home-app chooser (`Settings.ACTION_HOME_SETTINGS`).
- Switching back to App mode disables the alias again.

**Kiosk mode**, available only when ClockWall is device owner:
1. **Provisioning, done once by the user:**
   1. Factory-reset the tablet and skip adding a Google account.
   2. Install the APK.
   3. Run `adb shell dpm set-device-owner <package>/.kiosk.KioskAdminReceiver`.
   4. Settings then shows Kiosk as available. Until then, it shows these steps.
2. **On entering kiosk mode, the app:**
   - calls `setLockTaskPackages`, then `startLockTask()`;
   - calls `setKeyguardDisabled(true)` and `setStatusBarDisabled(true)`;
   - makes ClockWall the permanent home app with `addPersistentPreferredActivity`;
   - sets "stay on while plugged in" with `setGlobalSetting(STAY_ON_WHILE_PLUGGED_IN)`;
   - moves system updates to a quiet window, 2–4 am, with `setSystemUpdatePolicy`;
   - on Android 9 and later, uses `setLockTaskFeatures` to leave only what's needed.
3. **The way out:** press and hold the top-left corner for 5 seconds. A PIN pad appears. The PIN (4 to 8 digits) is set during setup and stored only as a salted hash (PBKDF2-HMAC-SHA256). A correct PIN offers:
   - **Leave kiosk for 10 minutes:** it re-locks by itself. Meanwhile ClockWall is off the lock-task list and the tablet's own launcher is the preferred home, so Home and other apps work normally; an in-app timer re-locks on time, with an alarm as the fallback (re-armed after a restart or an update). Settings also offers **Lock now**.
   - **Switch to App mode.**
   - **Remove device owner:** this is needed before the app can be uninstalled.
4. **If the PIN is forgotten,** the only recovery is adb or a factory reset. Setup says so clearly.

## 6. Setup and storage

- **First run:**
  1. Choose a mode.
  2. Add your calendar: scan a QR code, or type it in.
  3. Set your location: scan it with the same QR code, or search for a city.
  4. Set a PIN, if you chose Kiosk.
- **QR setup:** `android/setup-qr/index.html` is a single offline page. Open it on your laptop, paste the iCal link and your location, and it draws a QR code with no network access. The tablet scans it with CameraX and ZXing (no Google Play Services needed).
  - Payload: `{"v":1,"ical":"…","lat":12.97,"lon":77.59,"place":"Bengaluru"}`, plus an optional `"people":[{"name":"Alex","ical":"…"}]` (up to 6). A code's people replace the saved ones; someone already there by name keeps their colour.
  - The camera permission is asked for only at that moment.
- **Storage:**
  - **The iCal links** (the family one and one per person): encrypted with an AES-GCM key held in the Android Keystore, and saved in DataStore as ciphertext. We don't use Jetpack Security's `EncryptedSharedPreferences`, which is deprecated.
  - **Settings and to-do ticks:** DataStore (Preferences). People are a setting: a random id, a name and a colour each; their links are secrets, keyed by id.
  - **Downloaded data:** plain files in the app's private storage, exactly as received, so a failed download keeps the last good copy. Each person's calendar is `person-<id>.ics`, deleted when they're removed or unlinked.
  - **Backups:** `android:allowBackup="false"`, with data-extraction rules excluding everything, so the iCal link never ends up in a cloud backup.

## 7. Security model

The same principles as the web version:

| Rule | How |
|---|---|
| Outbound only | No servers or sockets. The only exported components are the launcher activity, the optional home alias, and three that only the system can reach: the device-admin receiver (`BIND_DEVICE_ADMIN`), the screen saver (`BIND_DREAM_SERVICE`) and WorkManager's job service (`BIND_JOB_SERVICE`). Library debug receivers are removed from the manifest |
| HTTPS only | Network security config blocks cleartext. Requests go only to `calendar.google.com`, `api.open-meteo.com` and `air-quality-api.open-meteo.com` |
| No accounts | No Google sign-in. The calendar is read through its read-only secret link |
| Minimal permissions | `INTERNET`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, and `CAMERA` at setup only (plus `WAKE_LOCK` and `FOREGROUND_SERVICE`, which WorkManager declares). The only other-app visibility is a `<queries>` for home apps, used to hand Home back to the tablet's launcher during a kiosk pause |
| Secrets stay secret | The iCal links (family and per person) are encrypted at rest, never logged, and never in crash reports. It can be replaced or cleared in Settings |
| Unpatched devices | The README's guest Wi-Fi advice applies, and setup links to it |
| Kiosk exit | Hashed PIN, and a lockout after 5 wrong tries (30 seconds, doubling) |

## 8. Testing and releases

- **Shared logic:** `commonTest`, run on the JVM, using the same fixtures as the web version.
- **UI:** screenshot tests of layouts A–H at fixed times (dawn, noon, sunset, night), with and without to-dos, at 16:9 and 16:10. Run with Roborazzi, on the JVM.
- **Sun path check:** the same rule as the web version. Step through 24 hours and assert that the sun or moon never overlaps the clock or the panels.
- **CI:** GitHub Actions (`.github/workflows/android.yml`) builds and tests every change. Publishing a GitHub Release tagged `android-vX.Y.Z` also builds the APK, signs it with the key from Actions secrets, and attaches `ClockWall-X.Y.Z.apk` and its SHA-256 to the release. The version name comes from the tag and the version code is calculated from it (X·10000 + Y·100 + Z). Actions are pinned to commit SHAs, and the signed build starts without a cache. Installs are by sideload or adb.
- **Ready for the Play Store later:**
  - Two build flavours from day one: `github`, which is built now, and `play`, which is added when needed. Both share all the code.
  - The signing key stays out of the repo, in GitHub Actions secrets, with a separate upload key for Play when the time comes.
  - The `play` flavour can be built as an Android App Bundle and may need changes for Play policies, especially for the device-admin (kiosk) part. So the kiosk code sits in its own package, where it can be kept, adjusted or left out for that flavour.
  - The app has no analytics or ads, so Play's Data safety form can honestly say "no data collected".

## 9. Build order (after review)

1. `shared`: model, calendar parser and rules, with tests ported from the web fixtures.
2. `androidApp`: App mode with layouts A–H, scenes and overlays. Settings and sync.
3. Setup: QR page and scanner.
4. Home screen mode, then Kiosk mode, then the screen saver.
5. README section and `AGENTS.md` notes for the Android version.

## 10. Resolved

- **Distribution:** GitHub Releases now, Play Store later (see section 8).
- **Photos:** a folder on the tablet for the first version. Immich or Google Photos later.
- **Portrait:** planned later. Layout code keeps sizes relative to the screen, so portrait variants can be added without reworking the landscape ones.
