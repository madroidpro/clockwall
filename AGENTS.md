# AGENTS.md: instructions for AI coding agents

This file is for AI agents (Claude Code, Copilot, Cursor, Codex and others) asked to **install**, **customise** or **extend** ClockWall for a user. Read it fully before changing anything. Human-facing docs are in [README.md](README.md).

## What this project is

ClockWall is a wall clock and dashboard that runs fully on one Windows 10 or 11 device, with no server. It was built for an old Surface RT, so its code deliberately sticks to what that device can run. It has two parts:

- `ClockWall/clock-wall.html` is a single self-contained page: HTML, CSS and JS in one file, with no build step and no dependencies.
- `ClockWall/update-calendar.ps1` is run by Windows Task Scheduler. It writes data files (`calendar.js`, `weather.js`, `air.js`, `battery.js`) next to the page, and the page loads them with `<script src>`.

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
| Photos | `list`, `usingScenes`, `showUrl()`, `next()`, `start()`, optional `photos.js` defining `PHOTOS` |
| Debugging | `window.ClockWallDebug.lightState()`, `.sunTimes()`, `.moonPhase()`, `.sceneSvg(n)` |

### Data file formats (written by the updater)

- `calendar.js`: `var CAL_UPDATED = "yyyy-MM-dd HH:mm:ss"; var CAL_ICS = "...raw .ics text, escaped...";`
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

## Style

Code comments are plain English sentences. User-facing text is short and friendly. Keep the page dependency-free and readable: someone should be able to open it in Notepad and follow it.

## Security: always tell the user

When you install or customise ClockWall for someone, **tell them these points in plain language before you finish**, even if they didn't ask. Many devices that run ClockWall no longer get security updates.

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

