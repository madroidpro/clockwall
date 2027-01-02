# ClockWall

**Give that old Windows or Android tablet in your drawer a second life as a beautiful wall clock, photo frame and family calendar. It's free, private and open source, and it takes about ten minutes to set up.**

ClockWall started as a way to rescue a 2012 Surface RT: a tablet with a slow processor, an outdated browser and no more Windows updates. If it runs well there, it runs well almost anywhere. It now comes in two versions that show exactly the same wall:

| | **Windows** | **Android** |
|---|---|---|
| **Runs on** | Any Windows 10 or 11 device, even a 2012 Surface RT | Any tablet with Android 7.0 or later |
| **What it is** | One web page and one small script, about 100 KB | An app, about 4 MB |
| **Install** | Copy a folder, run one script | Install the APK, then scan a QR code |
| **Extras** | Runs from a plain folder, nothing to install | Kiosk mode with a PIN, home-screen mode, screen saver while charging, kitchen timer |
| **Get started** | [Set it up on Windows](#set-it-up) | [Set it up on Android](#android-version) |

Both have no server, no account, no ads and no tracking.

### Why ClockWall

- **Works on the tablet you already have.** Windows 10 or 11, or Android 7.0 and later, which covers most tablets made since 2017. No new hardware, no subscription.
- **Featherweight.** On Windows, the whole thing is about 100 KB: one web page and one small script, with no install and no build step. It runs smoothly on a 1.3 GHz Tegra 3 with 2 GB of RAM.
- **A real appliance on Android.** Lock the tablet to the wall with Kiosk mode and a PIN, or make ClockWall the home screen so it comes back after every restart. Set it up by scanning a QR code, so you never type a long calendar address on a tablet keyboard.
- **No server, no account, no subscription.** Everything runs on the device itself. Weather and air quality come from Open-Meteo, which is free and needs no API key.
- **Private and security-minded.** No tracking, no analytics, no cloud, no open ports. Nothing signs into your Google account, and there's [clear guidance](#security) for running an unpatched device safely.
- **Beautiful without any setup.** Six illustrated scenes follow the real sun through the day, from dawn colours through golden evenings to the moon and stars at night. Add your own photos if you like.
- **Readable from across the room.** Four big-text layouts are made for a wall or a shelf.
- **Handy in the kitchen.** On Android, start a timer with one tap. A ring on the wall counts down, and a soft chime tells you when time's up.
- **Easy to change.** It's plain HTML, CSS and JavaScript that you can read in Notepad, and [`AGENTS.md`](AGENTS.md) lets an AI coding agent set it up or customise it for you.

![Layout A in the morning](docs/images/layout-a-morning.png)

| Big-text layout, midday | Big-text layout, evening | Night, with the real moon phase |
|---|---|---|
| ![Layout E](docs/images/layout-e-midday.png) | ![Layout G](docs/images/layout-g-evening.png) | ![Layout B](docs/images/layout-b-night.png) |

**On an Android tablet**

| A kitchen timer on the wall | Time's up | App, home screen or kiosk |
|---|---|---|
| ![Android: the wall with a kitchen timer running](docs/images/android-kitchen-timer.png) | ![Android: the time's up alert](docs/images/android-times-up.png) | ![Android: choosing a display mode](docs/images/android-display-modes.png) |

## What it shows

- **A large clock and the date**, in 12 or 24-hour time.
- **Built-in scenes that follow the sun.** Six illustrated scenes (hills, lake, seaside, pine forest, dunes, starry night) change with the time of day: dawn colours, a sun that rises and sets at your real local times, golden evenings, and the moon and stars at night. You don't need any photos.
- **Your own photos instead**, if you prefer. They crossfade at an interval you choose.
- **Your Google Calendar for the coming week.** Today's events, what's on now and what's next. Tap to open the full week, with a Sync button.
- **A month calendar.** In the week view, switch to *Month* for the whole month at a glance, and step back or ahead to any month in your calendar. Tap a day to see everything on it. It stays open for 2 minutes, so there's time to look around.
- **Weather** for the week, a **rain alert**, and **air quality** (Indian national AQI scale).
- **A colour per person.** Give each family member their own Google Calendar and colour, and their events show with their initial in that colour, everywhere on the wall. An event in two people's calendars shows once, with both. In the week view, tap a name to see just their week. Events in the family calendar can be marked too, by starting the title with a name: "Alex: haircut". [Set it up](#a-colour-per-person).
- **Countdowns.** Put a `*` in an event's title to get "3 days to …".
- **The tablet's battery level** and whether it's charging, coloured by what's left: green above 75%, yellow above 20%, red at 20% or less. On battery it also says roughly how long it will last ("about 5 h left"), so you know when to charge. The Android app works this out from how fast the level is falling, so the estimate appears after 10 minutes or so off the charger; on Windows it comes from Windows itself.
- **A to-do list** from a Google Calendar event, which you tick off on the wall.
- **Eight layouts.** A to D are standard, and E to H use big text you can read from across the room. Choose one in Settings.
- **On Android, also:** swipe from left to right on the wall to open the month calendar (turn it off in Settings → *Calendar*), a kitchen timer, Healthcare (a medicine schedule with dose reminders), a weekly meal plan, Kiosk and home-screen modes, a screen saver while charging, and setup by QR code. [More below](#android-version).

![The scenes through the day](docs/images/scenes-through-the-day.png)

## What you need (Windows)

For an Android tablet, skip to the [Android version](#android-version).

- A Windows 10 or 11 device with a browser and PowerShell 5.1, which both versions include. That covers:
  - ordinary PCs, laptops and tablets (x86, x64 or ARM);
  - a Surface RT running a Windows 10 on ARM32 build. This is the setup ClockWall was built and tested on.
- Not supported: Windows 7, 8.1 and Windows RT 8.1. They ship older PowerShell, and their Internet Explorer hasn't been tested.
- Internet access for the calendar, weather and air quality. The clock and scenes work offline.
- Optionally, a Google account for the calendar. A separate "wall" calendar works best.

## Set it up

These steps are for Windows. For Android, see [Android version](#android-version).

> **Before you start:** connect the device to your **guest Wi-Fi**, not your main home network. It's the single most effective way to keep an old, unpatched device away from everything else you own. [Why this matters](#security).

1. **Copy the folder.** Copy the `ClockWall` folder to `C:\ClockWall` on the device. Run it from there, not from a USB drive.
2. **Connect your calendar (optional).**
   1. In Google Calendar on a computer, open *Settings*, choose the calendar, and find *Integrate calendar*.
   2. Copy the *Secret address in iCal format*.
   3. Paste it into `C:\ClockWall\calendar-url.txt`, replacing the whole line, and save.

   Treat this address like a password: anyone who has it can read that calendar.
3. **Set your location.** Edit `weather-location.txt` to set your latitude, longitude and place name. It defaults to Bengaluru. To get coordinates, right-click a spot in Google Maps.
4. **Install the updater.** Right-click `install-schedule.bat` and choose *Run as administrator*. This:
   - creates a scheduled task that updates in the background every 5 minutes. The battery is read each run, the calendar and weather every 15 minutes, and air quality hourly.
   - opens the clock when Windows starts.
   - registers the *Update now* button.
   - runs a first update and shows the result.
5. **Open the clock.** Open `clock-wall.html` in the browser. Tap the screen, then *Full screen*, or press F11.

Tap anywhere to show the **Settings** button. In Settings you can:
- choose a layout;
- add photos and set the picture interval;
- switch 12 or 24-hour time;
- turn the calendar, weather, rain alert, AQI, countdowns and battery on or off;
- update right away.

### A colour per person

Each person needs a Google Calendar of their own (their personal one, or one made for them), and its secret iCal address. Then add a line for each person to `calendar-url.txt`, under the family calendar's address, up to 6:

```
https://calendar.google.com/calendar/ical/…family…/basic.ics
Alex: https://calendar.google.com/calendar/ical/…alex…/basic.ics
Sam (teal): https://calendar.google.com/calendar/ical/…sam…/basic.ics
```

Colours are picked in turn, or name one in brackets: coral, amber, lime, teal, sky, violet, pink, sand. The family line is optional. The next update downloads each calendar into its own file next to the clock. Events in the family calendar whose title starts with a person's name and a colon, like "Alex: haircut", count as theirs too; turn that off in Settings → *Calendar* → *Match names in event titles*.

On Android, add people in Settings → *Calendar* → *People*, or put them on the setup QR page, which makes one code for everyone's calendars. To add one person's calendar without typing it, press *Scan QR code* on their card: on their own phone or computer they open the setup page, fill in just their row, and hold it up to the tablet (a QR code of just their secret address works too). On the tablet a person doesn't need a calendar of their own: without one, their events come from the family calendar by name.

### Using your own photos

Use the *Add photos* button in Settings. To make the photos permanent:
1. Put them in `C:\ClockWall\photos`.
2. Create `photos.js` next to `clock-wall.html` containing:

```js
var PHOTOS = ["photos/beach.jpg", "photos/birthday.jpg"];
```

### Keeping the screen on

Under Windows power settings, set the screen to never turn off while plugged in. Then turn off the lock screen and screen saver. Unactivated Windows builds may limit personalisation, but power settings still work.

## How it works

```
Task Scheduler (every 5 min)
  └─ update-calendar.ps1 ──► Google Calendar (secret iCal link)
                         ──► Open-Meteo forecast and air quality
                         ──► battery status
        writes calendar.js, weather.js, air.js, battery.js
                               │
clock-wall.html ◄──────────────┘  loads them with <script> tags and refreshes
```

The page loads data with `<script>` tags rather than `fetch`, so it works from a `file://` path without a web server. It is written in ES5 JavaScript, so it runs on old Edge (EdgeHTML 15) on Windows RT. The page parses the iCal itself, including repeating events, exceptions and time zones.

## Files

| File | What it does |
|---|---|
| `clock-wall.html` | The whole wall: clock, scenes, layouts, settings, week view |
| `update-calendar.ps1` | Downloads calendar, weather, air quality and battery data |
| `install-schedule.bat` | Creates the scheduled task, startup shortcut and *Update now* handler |
| `calendar-url.txt` | Your secret iCal address, and one line per person if you use a colour per person. **Never share or commit it.** |
| `weather-location.txt` | Latitude, longitude and place name |
| `lock-down.bat` / `undo-lock-down.bat` | Hardening for an unpatched device (see [Security](#security)) |
| `README.txt` | Short offline copy of these steps |

These files are created by the updater: `calendar.js`, `weather.js`, `air.js`, `battery.js`, `update-log.txt`, `last-run.txt`, and with people, `calendar-family.ics` and `calendar-person-*.ics` (cached copies, used when a download fails; they hold calendar data, so keep them private too).

## Troubleshooting

| Symptom | What to check |
|---|---|
| No events appear | Open `update-log.txt`. Check that `calendar-url.txt` holds the full secret address, which ends in `basic.ics`. |
| "Updated" time doesn't change | Run `schtasks /Query /TN "ClockWall Calendar" /V /FO LIST` and look at *Last Result*. Then re-run `install-schedule.bat` as administrator; it logs to `install-log.txt`. |
| *Update now* asks to open an app | Allow it. The button runs the updater through a `clockwall:` link. |
| Weather is for the wrong place | Edit `weather-location.txt`, then use *Update now*. |

To remove the scheduled task, run this as administrator:
`schtasks /Delete /TN "ClockWall Calendar" /F`

## Android version

The same wall clock as an Android app, for tablets running **Android 7.0 or later** in landscape. That covers most tablets made since 2017, including cheap ones and ones that no longer get updates. It shows the same eight layouts, scenes, calendar, weather, air quality, countdowns and battery as the web version, and follows the same rules. Like the web version it has no server, no account, no ads and no analytics.

What the Android version adds:
- **Three ways to run:** as an ordinary app, as the tablet's home screen, or locked in Kiosk mode with a PIN. [Modes](#modes).
- **Setup by QR code.** Make a code on your computer and hold the tablet up to it. The secret calendar address is never typed on the tablet.
- **A kitchen timer** with a soft chime, usable in every mode.
- **Healthcare: a medicine schedule** for the household, with a reminder and one soft chime at dose time.
- **A meal plan for the week**, with *Dinner tonight* on the wall, plates built in a few taps, and the week's food balance (greens, dal, fruit, millets) at a glance. Made for South Indian homes, and it knows North Indian and general dishes too.
- **A screen saver** while the tablet charges.
- **Stays fresh by itself:** it updates in the background and starts again after a restart.

### Install it

1. On the tablet, download `ClockWall-x.y.z.apk` from the latest [Android release](https://github.com/madroidpro/clockwall/releases). Each release also has a `.sha256` file, if you want to check the download.
2. Open the file. Android asks you to allow installs from unknown sources (on newer versions, from your browser or file manager). Allow it, install, then turn that setting off again.

Or, from a computer with the Android platform tools: `adb install ClockWall-x.y.z.apk`.

### Set up the app

The first time it opens, ClockWall walks you through a few steps:

1. **Choose a mode** (below). You can change it later in Settings → *Display mode*.
2. **Calendar and location.** The easy way is a QR code, so you never type the secret iCal address on the tablet:
   1. On a computer, download [`android/setup-qr/index.html`](android/setup-qr/index.html) and open it in a browser. It works offline and sends nothing anywhere.
   2. Paste your calendar's secret address (see [Set it up](#set-it-up) above for where to find it) and pick your city. To give family members [their own colour](#a-colour-per-person), add each one's name and calendar address too.
   3. Hold the tablet up to the QR code the page shows.

   A QR code of just the secret address, made any other way, works too (for the calendar only). You can also *Type it in instead*, or *Skip for now*. The camera is only used to read the code.
3. **Pick a PIN**, if you chose Kiosk.

To show your own pictures instead of the built-in scenes, pick a folder of photos on the tablet in Settings → *Photos*.

### Modes

| Mode | What it does | Good for |
|---|---|---|
| **App** | An ordinary app you open from the launcher. | Trying it out, or a tablet you still use for other things |
| **Home screen** | ClockWall becomes the tablet's home screen, so pressing Home or restarting brings back the wall. Switch the home app back any time in Settings. | A tablet that mostly stays on the wall |
| **Kiosk** | Locks the tablet to ClockWall: no status bar, notifications, Home or Back, and the screen stays on while plugged in. System updates install between 2 and 4 am. | A wall-mounted tablet in a shared space |

**Setting up Kiosk mode.** Android only allows this for a "device owner" app, which can only be set on a tablet with no accounts on it:

1. Factory-reset the tablet and skip adding a Google account during setup.
2. Install ClockWall, then turn on USB debugging (Settings → About tablet → tap *Build number* seven times, then Settings → System → Developer options).
3. From a computer, run:
   ```sh
   adb shell dpm set-device-owner com.madroid.clockwall/.kiosk.KioskAdminReceiver
   ```
4. Open ClockWall, choose Kiosk, and pick a PIN of 4 to 8 digits.

**Leaving Kiosk mode.** Hold the top-left corner of the screen for 5 seconds, then enter the PIN. You can then:
- leave for 10 minutes (it locks again by itself);
- switch to App mode;
- remove device owner, after which ClockWall can be uninstalled normally.

After 5 wrong PINs it makes you wait 30 seconds, doubling after each further mistake. If you forget the PIN, the only way out is a factory reset, so keep it somewhere safe.

**Kitchen timer.** Tap the wall, then *Timer*, and pick 1, 3, 5, 10, 15 or 30 minutes, or set your own time. A small ring on the wall shows the time left; tap it to pause, add a minute or cancel. When time's up, ClockWall chimes softly every few seconds for a minute and shows a big *Time's up* until you tap it. The chime follows the tablet's alarm volume, so it still sounds when media is muted. It works in every mode, including Kiosk. In App mode it only chimes while ClockWall is open. The timer is an Android-only extra; the web version doesn't have it.

**Healthcare (medicines).** Tap the wall, then *Healthcare*. Add a medicine in four steps: who it's for, what it is and how much, when (morning, afternoon, evening or night, with or without food), and for how long. Or add an event to Google Calendar whose title starts with 💊, like "💊 Sam: Cough syrup 5 ml", set to repeat; it shows up at the next sync. At dose time a card shows who takes what, chimes once and goes by itself after 2 minutes, and the wall keeps a small *Due now* card until someone taps *Taken*. The page shows today's doses, the last 7 days and what's running low. Anyone can tick a dose; in Kiosk mode, changing the list needs the PIN. Everything stays on the tablet, and it's a reminder, not medical advice. Settings → *Medicines* turns the wall card, the reminder and the chime on or off. Healthcare is an Android-only extra.

**Meal plan.** Tap the wall, then *Meals*, for the week's breakfast, lunch and dinner. Tap an empty meal and build the plate: tap a plate you've had before, or tap each item (rice, sambar, rasam, beans poriyal, curd), grouped the way the meal is put together. Or choose *Leftovers*, *Takeaway*, *Eating out* or *No meal*, or type a new dish (the keyboard's mic works too); it becomes a favourite, and ClockWall asks once which food groups it has, with its guess from the name ready. Tap someone's face if they're out, and switch on *Every Thursday* for a standing dish like pizza night. *Copy last week* fills the week's empty meals from last week, and *Fill the gaps* suggests dishes for the rest from your favourites, never the same dish twice within 4 days; tap one to swap it, then *Use these*. You can also plan from your phone: an event in Google Calendar whose title starts with 🍽, like "🍽 Dinner: Pizza night", becomes that day's meal ("Sam is out" in the description marks Sam out). The wall shows the next meal: breakfast until 10 am, lunch until 2 pm, then dinner. Each meal shows coloured dots for its food groups, after ICMR-NIN's *My Plate for the Day* (rice & grains, millets, dal & pulses, curd & milk, vegetables, greens, fruit, nuts & seeds, egg, fish & meat), and the top of the week says how it's going in plain words, amber where it's light, like "Greens on 1 day". *Fill the gaps* then leans towards plates with what's missing. It counts groups, not grams: a nudge for a varied week, not diet advice. Settings → *Meals* picks the meals (Snacks too), the first day of the week, the dish list (South Indian when the wall's location is in the south, or North Indian or General), the food groups on or off, and whether Kiosk mode needs the PIN to change the plan. Everything stays on the tablet; suggestions are worked out on it, not by any online service. The meal plan is an Android-only extra.

**Light and dark pages.** Settings and the pages over the wall (week, month, to-do, weather, Healthcare, Meals, the timer) come in a light look by day and a dark one at night, following the night hours in Settings → *Clock & night*. Under *Appearance* you can instead follow the tablet's own dark theme setting, or keep them always light or always dark. The wall itself keeps its sky or photos whichever you pick. Android only.

**Screen saver.** In any mode, ClockWall can also be the tablet's screen saver while it charges. Settings → *Display mode* → *Show as screen saver while charging* opens Android's settings, where you pick ClockWall.

### Keeping it fresh

The calendar, weather and air quality update in the background every 15 minutes, and every few minutes while the wall is on screen. *Update now* in Settings updates everything at once. A failed download keeps the last good copy.

### Android security

The web version's [security advice](#security) applies here too: put the tablet on your guest Wi-Fi, use it only as a clock, and use a dedicated calendar. In addition:

- **Outbound HTTPS only,** to `calendar.google.com`, `api.open-meteo.com` and `air-quality-api.open-meteo.com`. No servers, no open ports, no cleartext traffic.
- **The secret iCal address is encrypted** on the tablet, never logged, and left out of Android backups. Replace or clear it in Settings.
- **Few permissions:** internet, network state, starting after a restart, and the camera for the setup QR code only. There's no location permission: you pick your city.
- **The Kiosk PIN is stored as a salted hash,** never as the PIN itself.

### Build it yourself

You need JDK 17 or later and the Android SDK.

```sh
cd android
./gradlew :shared:jvmTest :androidApp:testGithubDebugUnitTest   # tests
./gradlew :androidApp:assembleGithubDebug                       # debug APK
```

How the Android version is put together is in [`android/ARCHITECTURE.md`](android/ARCHITECTURE.md).

### Releases (for maintainers)

[`.github/workflows/android.yml`](.github/workflows/android.yml) builds and tests every change under `android/`. When a GitHub Release is published with a tag like `android-v1.2.3`, it also builds the APK, signs it, and attaches `ClockWall-1.2.3.apk` and its `.sha256` file to the release. The version name is taken from the tag, and the version code is calculated from it (1.2.3 → 10203).

The signing key is never in the repository. Create it once and keep a backup somewhere safe: an Android app can only be updated with the same key.

```sh
keytool -genkeypair -keystore clockwall-release.jks -alias clockwall \
  -keyalg RSA -keysize 4096 -validity 10000
base64 -i clockwall-release.jks | pbcopy      # macOS; on Linux: base64 -w0 clockwall-release.jks
```

Then add these under the repository's *Settings → Secrets and variables → Actions*:

| Secret | Value |
|---|---|
| `CLOCKWALL_KEYSTORE_BASE64` | The base64 text copied above |
| `CLOCKWALL_KEYSTORE_PASSWORD` | The keystore password |
| `CLOCKWALL_KEY_ALIAS` | `clockwall` |
| `CLOCKWALL_KEY_PASSWORD` | The key password |

For a local signed build, set `CLOCKWALL_KEYSTORE` to the `.jks` file's path, set the other three variables, and run `./gradlew -Pclockwall.version=1.2.3 :androidApp:assembleGithubRelease`. Without them, the release APK is built unsigned.

## For AI coding agents

[`AGENTS.md`](AGENTS.md) explains how to set up, customise or extend ClockWall (web or Android) for someone, and which constraints not to break. If you use an agent such as Claude Code, Copilot or Cursor, point it at this repository and ask it to follow `AGENTS.md`.

## Security

Old tablets are perfect for a wall clock, but most no longer get security updates, and the Surface RT build ClockWall started on never will. So ClockWall is designed to need as little trust as possible, and this section shows how to run it safely. It only takes a few minutes.

**How ClockWall keeps its footprint small**
- **Outbound only.** It only makes outgoing HTTPS requests, to Google Calendar and Open-Meteo. It opens no ports, runs no web server and accepts no incoming connections.
- **No accounts on the device.** You never sign into Google on the tablet. The calendar is read through a private iCal link, so a compromised tablet can't reach your email, Drive or contacts.
- **Read-only calendar access.** The link can show events but can't change or delete anything.
- **No API keys, no tracking, no telemetry.** There are no credentials to steal and no data leaves the device except the requests above.
- **A harmless link handler.** The *Update now* button uses a `clockwall:` link that only runs the updater. It passes nothing from the link to the script, so a web page that triggers it can at most cause an extra refresh.

**What you should do**
1. **Put it on your guest Wi-Fi, not your home network.** This matters most. A guest network (with client isolation, if your router offers it) keeps an unpatched device away from your laptops, phones, NAS and cameras. If the tablet were ever compromised, it would have nowhere to go.
2. **Run `lock-down.bat` as administrator, then restart.** It blocks all incoming connections, turns off file sharing and the outdated SMB 1 protocol, and marks networks as Public. `undo-lock-down.bat` reverses the main parts.
3. **Use it only as a clock.** Don't browse the web, sign into accounts or keep personal files on it.
4. **Use a dedicated calendar.** Share only the events you want on the wall to a separate "wall" calendar, and use that calendar's secret link. Treat the link like a password: don't post it, screenshot it or commit it. If it ever leaks, reset it in Google Calendar under *Settings → (calendar) → Integrate calendar*. The old link then stops working.
5. **Keep it single-purpose.** The updater runs as SYSTEM so it works with nobody signed in, which means anyone who can edit `C:\ClockWall` could run code with full rights. On a dedicated wall device that's fine. On a shared PC, make sure only you can sign in, or run the task under your own account.

If you find a security problem, please open an issue, or [contact me privately](https://github.com/madroidpro/clockwall/security) for anything sensitive.

## Credits

Weather and air-quality data by [Open-Meteo.com](https://open-meteo.com/) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)).

## License

[MIT](LICENSE)
