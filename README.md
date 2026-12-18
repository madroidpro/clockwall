# ClockWall

**Give that old Windows tablet in your drawer a second life as a beautiful wall clock, photo frame and family calendar. It's tiny, free and private, and it takes about ten minutes to set up.**

ClockWall started as a way to rescue a 2012 Surface RT: a tablet with a slow processor, an outdated browser and no more Windows updates. If it runs well there, it runs well almost anywhere. Any Windows 10 or 11 device will do, from a decade-old tablet to a current laptop.

### Why ClockWall

- **Featherweight.** The whole app is about 100 KB: one web page and one small script. There's nothing to install, no app store, no runtime and no build step. Copy a folder and open a file.
- **Made for old hardware.** It runs smoothly on a 1.3 GHz Tegra 3 with 2 GB of RAM. The background updater wakes for a few seconds every 5 minutes and then sleeps.
- **No server, no account, no subscription.** Everything runs on the device itself. Weather and air quality come from Open-Meteo, which is free and needs no API key.
- **Private and security-minded.** No tracking, no analytics, no cloud, no open ports. Nothing signs into your Google account, and there's [clear guidance](#security) for running an unpatched device safely.
- **Beautiful without any setup.** Six illustrated scenes follow the real sun through the day, from dawn colours through golden evenings to the moon and stars at night. Add your own photos if you like.
- **Readable from across the room.** Four big-text layouts are made for a wall or a shelf.
- **Easy to change.** It's plain HTML, CSS and JavaScript that you can read in Notepad, and [`AGENTS.md`](AGENTS.md) lets an AI coding agent set it up or customise it for you.

![Layout A in the morning](docs/images/layout-a-morning.png)

| Big-text layout, midday | Big-text layout, evening | Night, with the real moon phase |
|---|---|---|
| ![Layout E](docs/images/layout-e-midday.png) | ![Layout G](docs/images/layout-g-evening.png) | ![Layout B](docs/images/layout-b-night.png) |

## What it shows

- **A large clock and the date**, in 12 or 24-hour time.
- **Built-in scenes that follow the sun.** Six illustrated scenes (hills, lake, seaside, pine forest, dunes, starry night) change with the time of day: dawn colours, a sun that rises and sets at your real local times, golden evenings, and the moon and stars at night. You don't need any photos.
- **Your own photos instead**, if you prefer. They crossfade at an interval you choose.
- **Your Google Calendar for the coming week.** Today's events, what's on now and what's next. Tap to open the full week, with a Sync button.
- **Weather** for the week, a **rain alert**, and **air quality** (Indian national AQI scale).
- **Countdowns.** Put a `*` in an event's title to get "3 days to …".
- **The tablet's battery level** and whether it's charging.
- **Eight layouts.** A to D are standard, and E to H use big text you can read from across the room. Choose one in Settings.

![The scenes through the day](docs/images/scenes-through-the-day.png)

## What you need

- A Windows 10 or 11 device with a browser and PowerShell 5.1, which both versions include. That covers:
  - ordinary PCs, laptops and tablets (x86, x64 or ARM);
  - a Surface RT running a Windows 10 on ARM32 build. This is the setup ClockWall was built and tested on.
- Not supported: Windows 7, 8.1 and Windows RT 8.1. They ship older PowerShell, and their Internet Explorer hasn't been tested.
- Internet access for the calendar, weather and air quality. The clock and scenes work offline.
- Optionally, a Google account for the calendar. A separate "wall" calendar works best.

## Set it up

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
| `calendar-url.txt` | Your secret iCal address. **Never share or commit it.** |
| `weather-location.txt` | Latitude, longitude and place name |
| `lock-down.bat` / `undo-lock-down.bat` | Hardening for an unpatched device (see [Security](#security)) |
| `README.txt` | Short offline copy of these steps |

These files are created by the updater: `calendar.js`, `weather.js`, `air.js`, `battery.js`, `update-log.txt`, `last-run.txt`.

## Troubleshooting

| Symptom | What to check |
|---|---|
| No events appear | Open `update-log.txt`. Check that `calendar-url.txt` holds the full secret address, which ends in `basic.ics`. |
| "Updated" time doesn't change | Run `schtasks /Query /TN "ClockWall Calendar" /V /FO LIST` and look at *Last Result*. Then re-run `install-schedule.bat` as administrator; it logs to `install-log.txt`. |
| *Update now* asks to open an app | Allow it. The button runs the updater through a `clockwall:` link. |
| Weather is for the wrong place | Edit `weather-location.txt`, then use *Update now*. |

To remove the scheduled task, run this as administrator:
`schtasks /Delete /TN "ClockWall Calendar" /F`

## For AI coding agents

[`AGENTS.md`](AGENTS.md) explains how to set up, customise or extend ClockWall for someone, and which constraints not to break. If you use an agent such as Claude Code, Copilot or Cursor, point it at this repository and ask it to follow `AGENTS.md`.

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
