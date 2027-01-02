# AGENTS.md: instructions for AI coding agents

This file is for AI agents (Claude Code, Copilot, Cursor, Codex and others) asked to **install**, **customise** or **extend** ClockWall for a user. Read it fully before changing anything. Human-facing docs are in [README.md](README.md).

## What this project is

ClockWall is a wall clock and dashboard that runs fully on one Windows 10 or 11 device, with no server. It was built for an old Surface RT, so its code deliberately sticks to what that device can run. It has two parts:

- `ClockWall/clock-wall.html` is a single self-contained page: HTML, CSS and JS in one file, with no build step and no dependencies.
- `ClockWall/update-calendar.ps1` is run by Windows Task Scheduler. It writes data files (`calendar.js`, `weather.js`, `air.js`, `battery.js`) next to the page, and the page loads them with `<script src>`.

There is also an Android version in `android/`, a Kotlin app that follows the same rules. The hard constraints below are for the web version; the Android ones are in [Android version](#android-version-android). The security rules at the end apply to both.

## Hard constraints (do not break these)

1. **ES5 only in `clock-wall.html`.** ClockWall runs on any Windows 10 or 11 device, but it must keep working in the oldest browser it supports: EdgeHTML 15, the Edge that ships with Windows 10 build 15035 and early-2017 builds. That browser is what the Surface RT runs, and it's the setup ClockWall was first built and tested on. Newer browsers handle ES5 fine, so this costs nothing elsewhere. Do not use any of these:
   - `let`/`const`, arrow functions, template literals, classes;
   - `Promise`/`async`, `fetch`;
   - spread or destructuring, `Array.prototype.includes`, `Object.assign`;
   - CSS grid gaps or custom properties used for layout.

   Check with:
   ```sh
   npx acorn --ecma5 --silent extracted.js
   ```
   Extract every `<script>` block into `extracted.js` first.
2. **No web server, no CORS.** The page is opened as `file:///C:/ClockWall/clock-wall.html`. Data must arrive as JS files that set globals, such as `var WEATHER = {...};`. Never switch to `fetch`/XHR on local files.
3. **One file.** Keep markup, styles and script inside `clock-wall.html`, and draw scenes as inline SVG data URIs. Don't add external libraries, CDNs or fonts.
4. **PowerShell 5.1, including ConstrainedLanguage mode.** Normal PCs run PowerShell in full mode, but Windows RT and locked-down PCs run it in ConstrainedLanguage, so `update-calendar.ps1` must avoid:
   - `Add-Type` and .NET method calls on arbitrary types;
   - `[System.*]::` static calls, except the few core types already used;
   - classes and PowerShell 7 syntax (`??`, `?.`, ternary).

   `Invoke-WebRequest` is the download method, with `certutil -urlcache` as the fallback. Keep the file plain ASCII.
5. **Old Edge storage.** Wrap every `localStorage` access in `try/catch`. Settings are stored there.
6. **Size in `vw`.** Layouts are sized in viewport units so they scale from 1366×768 up to 4K. Keep big-text layouts (E–H) readable from about 3 m away.
7. **Never commit secrets.** `calendar-url.txt` holds the user's *secret* Google Calendar iCal address. Never print it, log it, paste it into chat, or commit it. When helping a user, have them paste it into the file themselves.

## Repository map

```
ClockWall/                  <- the deployable folder; users copy it to C:\ClockWall
  clock-wall.html           page: clock, scenes, layouts a–h, settings, week view, iCal parser
  update-calendar.ps1       updater: calendar, Open-Meteo weather and AQI, battery; -Force updates all
  install-schedule.bat      admin installer: scheduled task (SYSTEM, every 5 min), startup link, clockwall: protocol
  calendar-url.txt          template; user pastes their secret iCal URL
  weather-location.txt      "lat, lon, Place name"
  lock-down.bat / undo-lock-down.bat   optional firewall/SMB hardening
  README.txt                offline quick-start
docs/images/                screenshots for README.md
```

### Inside `clock-wall.html` (search for these names)

| Area | Key identifiers |
|---|---|
| Settings and persistence | `save(key, val)`, `laySel`, `intSel`, `INTERVAL`, `layout` |
| Calendar parsing | `ICAL.expand` (RRULE DAILY/WEEKLY/MONTHLY/YEARLY, EXDATE, RECURRENCE-ID, VTIMEZONE) |
| Which event to show | `nextEvent(wk)`, `nextKicker(ev)`: in progress, then later today, then all-day today, then upcoming |
| Layouts | `renderAll()`; big layouts live under `#big` and use `fitLater`/`runFits` to shrink long titles |
| Scenes and time of day | `SCENES[]`, `lightState()`, `SKY` keyframes (relative to sunrise and sunset), `ARCS` (sun path per layout), `moonPhase()`, `tone()` |
| Month view | `monthGrid()` (Monday first, 4 to 6 weeks), `buildMonth()`, `monthView()` (cached per month until new data), `expandRange()` (expands the whole calendar files for any dates), `renderMonth()`, `calView`, `MONTH_CLOSE` |
| Colour per person | `PEOPLE_COLORS`, `people`, `mergePeople()` (dedupes an event found in several calendars), `namePrefix()` ("Alex: …" titles, setting `matchNames`), `whoMark()`, `withWho()`, `whoBar()`, the week view's `weekWho` filter |
| Photos | `list`, `usingScenes`, `showUrl()`, `next()`, `start()`, optional `photos.js` defining `PHOTOS` |
| Debugging | `window.ClockWallDebug.lightState()`, `.sunTimes()`, `.moonPhase()`, `.sceneSvg(n)` |

### Data file formats (written by the updater)

- `calendar.js`: `var CAL_UPDATED = "yyyy-MM-dd HH:mm:ss"; var CAL_ICS = "...raw .ics text, escaped...";` and, when `calendar-url.txt` has person lines (`Name: url` or `Name (colour): url`), `var CAL_PEOPLE = [{"name": "...", "color": "teal" or "", "ics": "..." or null}];`. `CAL_ICS` is then the family calendar, or `null` if there's none. Example names in code, tests and docs are made up (Alex, Sam, Jamie, Robin): never use a real family's names.
- `weather.js`: `var WEATHER = <Open-Meteo forecast JSON>;`, with `current`, `daily` (`time`, `weather_code`, `temperature_2m_max/min`, `precipitation_probability_max`, `sunrise`, `sunset`) and `hourly` precipitation. Also `WEATHER_PLACE` and `WEATHER_UPDATED`.
- `air.js`: `var AIR_UPDATED = "..."; var AIR = <Open-Meteo air-quality JSON>;`. The page computes the Indian CPCB AQI from 24 h PM2.5/PM10.
- `battery.js`: `var BATTERY = {"percent": n, "online": bool, "charging": bool, "updated": "..."};`

Open these files in the repo before relying on exact field names: the updater is the source of truth.

## Task: install ClockWall for a user

Agents usually can't reach the target tablet. Guide the user step by step, or prepare files on their PC for them to copy over.

1. Confirm the device runs Windows with PowerShell 5.1 or later and has a browser. To check, have the user run `$PSVersionTable.PSVersion` and `$ExecutionContext.SessionState.LanguageMode`.
2. Have them copy `ClockWall/` to `C:\ClockWall`, not a USB drive, because the scheduled task runs from that path.
3. Location: write `weather-location.txt` as `lat, lon, Place name`. Look up coordinates for their city if needed.
4. Calendar: tell them how to get Google Calendar → Settings → (calendar) → Integrate calendar → *Secret address in iCal format*. **They paste it into `calendar-url.txt` themselves.**
5. They right-click `install-schedule.bat` → *Run as administrator*. Success means the window reports the task account and `last-run.txt` appears. On failure, ask for `install-log.txt` and `update-log.txt`.
6. They open `clock-wall.html`, then tap → *Full screen*, then Settings to pick a layout.

On a normal Windows 10/11 PC the same steps work. Any modern browser is fine there.

## Task: customise or extend

- **New layout:**
  - add an `<option>` to `laySel` and its letter to the `"abcdefgh"` validation string;
  - add a branch in the layout rendering;
  - add an entry to `ARCS` so the sun and moon avoid the new layout's clock and panels.
- **New scene:** add a function to `SCENES` that takes the light state `s`:
  - build it with `skyScene(s, ownTopColour, ownBottomColour, body)`;
  - pass land and water colours through `tone(hex, s)`;
  - place it before `{sun, moon}`-dependent extras like `glints()`;
  - update the scene count used in `start()` (`sceneOrder`).
- **New data source:**
  - fetch it in `update-calendar.ps1` with its own staleness interval;
  - write `something.js` assigning one global;
  - add a `<script>` refresh in the page the same way `weather.js` is reloaded.

  Prefer free, keyless APIs. Keys would have to live in a plain file on an unpatched device.
- **Different calendar provider:** anything that publishes an iCal (`.ics`) URL works unchanged, for example Outlook.com and iCloud public calendars.

## Verify before you hand back

1. **ES5 parse check** on the extracted scripts (constraint 1).
2. **Headless render** at 1366×768 with Playwright or a browser:
   - check every layout (`a`–`h`) for page errors;
   - screenshot at several fake times (dawn, noon, sunset, night) by overriding `Date`;
   - use sample `calendar.js`/`weather.js` files.
3. **Sun path check:** for each layout, step through 24 h in 10-minute steps. Assert that the sun or moon disc from `ClockWallDebug.lightState()` doesn't overlap `#time`, `#date` or the weather badge while it's above the horizon.
4. **PowerShell:** keep the file ASCII. If you can, run `update-calendar.ps1 -Force -DataDir <tmp>` on Windows and inspect the generated `.js` files.
5. Never include a real iCal URL in test data, screenshots, commits or logs.

## Android version (`android/`)

A Kotlin Multiplatform project: `shared/` holds all the rules (calendar, events, to-dos, weather, AQI, sky), and `androidApp/` is the Compose app with the modes, sync, photos and kiosk. Read [`android/ARCHITECTURE.md`](android/ARCHITECTURE.md) before changing it.

### Hard constraints (Android)

1. **`clock-wall.html` is the reference.** The Android version must show exactly what the web version shows. When a rule changes in `clock-wall.html`, port it to `shared/`, then run `node tools/web-parity/golden.js` (from `android/`) to refresh the expected results, and make `ParityTest` pass. Never edit the files under `parity/expected/` by hand.

   Colour per person is shared: `mergePeople` and friends in the page are `people/People.kt` in `shared/`, checked by `ParityTest` against `parity/people-*.ics`. On Android a person may have no calendar link (their events come from "Name:" titles only); the web version only knows people with a link in `calendar-url.txt`.

   The agreed exceptions are the kitchen timer (`tools/`, `ui/tools/`), an Android-only tool that sits on top of the wall and never changes a layout, and the swipe to open the calendar (`WallScreen`, setting `swipeCalendar`, on by default): a left-to-right swipe anywhere on the wall opens the month view, and Healthcare, the medicine schedule (`shared/.../health/`, `ui/health/`, `data/HealthStore.kt`, Settings → *Medicines*): its card uses the timer chip's spot when no timer runs, and calendar events whose title starts with 💊 become doses and leave the event strip, week view and countdowns on Android only (the month view and the web version still show them), and the meal plan (`shared/.../meals/`, `ui/meals/`, `data/MealStore.kt`, Settings → *Meals*): a week of meals, its card leads layout A's event strip and otherwise uses the timer chip's spot last (after a timer and a dose), and calendar events whose title starts with 🍽 become meals and leave the strip the same way. Fill the gaps picks from the household's own favourites on the tablet: no AI service or any other network call. Food balance (`meals/Food.kt`) counts food groups after ICMR-NIN's My Plate, never grams or per-person targets; keep it a nudge, not diet advice, and don't add a nutrition API or database download. The pages' light and dark look (`ui/theme/Theme.kt` `Palette`, Settings → *Clock & night* → Appearance, default light by day and dark in the night hours) is Android-only too: it changes Settings and the pages over the wall, never the wall itself, whose sky, photos and dark-glass panels always draw with `Palettes.Dark`. Put page colours in `Palette` (both looks), not as `Color(...)` literals, and keep the dark look pixel-identical when you add one. Don't add other Android-only features without the owner's say-so. If you move a layout's clock, date, weather or panels, check the timer chip's spot (`timerSpot`) still fits: `SunPathTest` fails if the chip covers any of them or the sun's path.
2. **Network:** outbound HTTPS only, and only to `calendar.google.com`, `api.open-meteo.com` and `air-quality-api.open-meteo.com`. Cleartext is blocked in the network security config. No servers, sockets or local listeners.
3. **No dependency that phones home.** No Firebase, Google Play Services, analytics, crash reporting, ads or remote config. Setup QR decoding uses ZXing's core library, which is offline, not ML Kit. Before adding a library, check what it adds to the merged manifest and whether it makes network calls.
4. **Manifest:** don't add a permission, an exported component or a `<queries>` entry without explaining why to the user. The current lists are in ARCHITECTURE.md section 7, which must be updated to match.
5. **Secrets:**
   - The iCal links (the family one and each person's, `ical-person-<id>`) are kept encrypted (`data/SecretStore.kt`). Never log them, never put them in an exception message or `toString` (`PersonCalendar` masks its link), and keep them out of backups. People's names and colours are plain settings; their downloaded calendars are cache files `person-<id>.ics`, deleted when the person is removed or unlinked.
   - Healthcare's medicines and ticks are health data: they stay in their own DataStore (`health`), excluded from backups like everything else, and are never logged, synced or put in an exception message (`Medicine` and `Dose` mask their `toString`). Only ever use made-up people and medicines in tests, screenshots and docs. It's a reminder, never medical advice: don't add dosing suggestions or interaction checks.
   - The meal plan stays in its own DataStore (`meals`), excluded from backups, never logged or synced. Use made-up people and dishes in tests, screenshots and docs.
   - The Kiosk PIN is stored only as a salted PBKDF2 hash (`kiosk/Pin.kt`).
   - The release signing key lives only in GitHub Actions secrets. Never commit a keystore, password or `key.properties`; `*.jks` and `*.keystore` are git-ignored.
6. **Kiosk code stays in `kiosk/`,** so a future `play` flavour can adjust it or leave it out. Don't set `lockTaskMode` in the manifest, and don't disable the home alias while kiosk is paused: both were tried and break leaving and re-entering kiosk.
7. **minSdk 24, landscape only.** Layout sizes stay relative to the screen, so portrait can be added later.

### Android repository map

```
android/
  ARCHITECTURE.md             design, security model, release plan
  shared/src/commonMain/      rules ported from clock-wall.html (no Android imports)
  shared/src/commonTest/      tests, with resources/parity/ shared with the web version
  androidApp/src/main/        app: ui/ (wall, settings, setup, tools), sync/, photos/, setup/ (QR),
                              kiosk/ (device owner, lock task, PIN), saver/ (screen saver), system/,
                              tools/ (kitchen timer and its chime), ui/health/ (Healthcare: medicines),
                              ui/meals/ (the meal plan)
  androidApp/src/test/        Robolectric and Roborazzi screenshot tests
  setup-qr/index.html         offline page that turns the calendar link and city into a QR code
  tools/web-parity/           golden.js: runs clock-wall.html's own functions for the parity tests
  tools/setup-qr/             make-fixtures.js: QR codes from the page, checked by SetupPageTest
.github/workflows/android.yml CI: tests on every change, signed APK on android-v* releases
```

### Task: install the Android version for a user

1. It needs a tablet running Android 7.0 or later. The user downloads `ClockWall-x.y.z.apk` from the latest `android-v*` GitHub release and installs it, or runs `adb install`.
2. For the calendar, have them open `android/setup-qr/index.html` on their own computer and paste the secret iCal link there themselves. The app scans the QR code. **Never ask them to paste the link into chat.**
3. Home screen mode needs nothing extra. Kiosk mode needs ClockWall as device owner: a factory-reset tablet with no accounts, then `adb shell dpm set-device-owner com.madroid.clockwall/.kiosk.KioskAdminReceiver`. Warn them that a forgotten PIN means a factory reset.

### Verify before you hand back (Android)

From `android/`:

```sh
node tools/web-parity/golden.js --check         # web results are up to date
node tools/setup-qr/make-fixtures.js --check    # QR fixtures match the page
./gradlew :shared:jvmTest :shared:testAndroidHostTest :androidApp:testGithubDebugUnitTest
./gradlew :androidApp:recordRoborazziGithubDebug  # screenshots, in androidApp/build/outputs/roborazzi/
```

Look at the screenshots for any layout you changed, at both 16:9 and 16:10. If you try Kiosk mode on an emulator, use a new throwaway one, never the user's own.

## Style

Code comments are plain English sentences. User-facing text is short and friendly. Keep the page dependency-free and readable: someone should be able to open it in Notepad and follow it.

## Security: always tell the user

When you install or customise ClockWall for someone, **tell them these points in plain language before you finish**, even if they didn't ask. Many devices that run ClockWall no longer get security updates. On Android, points 1, 3 and 4 apply, and in Kiosk mode remind them to keep the PIN safe.

1. **Guest network.** Recommend putting the device on the router's guest Wi-Fi, ideally with client isolation, instead of the main home network. Explain why: an unpatched device should never sit next to their laptops, phones, NAS or cameras.
2. **Lock-down.** Offer to walk them through `lock-down.bat` (run as administrator, then restart). It blocks inbound connections, disables file sharing and SMB 1, and sets networks to Public.
3. **Appliance use only.** No browsing, no sign-ins and no personal files on the device.
4. **The secret iCal link.** It grants read access to that calendar. Suggest a dedicated "wall" calendar. Tell them how to reset the link if it leaks (Google Calendar → Settings → calendar → Integrate calendar → Reset), and never ask them to paste it into chat.
5. **SYSTEM task.** The updater runs as SYSTEM, so write access to `C:\ClockWall` equals full control of the machine. Fine on a dedicated device. On a shared PC, suggest running the task as their own user (`install-schedule.bat` falls back to this automatically if SYSTEM fails).

When you extend ClockWall, don't weaken this:
- no inbound listeners or local web servers;
- no stored passwords or API keys;
- no arguments passed from the `clockwall:` link into the script;
- no new data sources that need sign-in;
- outbound HTTPS only.

If a feature truly needs one of these, explain the risk to the user and let them decide.

