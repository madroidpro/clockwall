# Web parity check

The Android version must show exactly what the web version shows. These scripts run the rules
inside `ClockWall/clock-wall.html` itself (copied out of the page by function name, not rewritten)
on shared test cases, and save the results the Kotlin tests compare against.

| File | What it is |
|---|---|
| `shared/src/commonTest/resources/parity/cases.json` | The cases: times, time zones, settings |
| `…/parity/calendar.ics`, `todo.ics` | Test calendars. Made up: never put a real iCal address or calendar here |
| `…/parity/weather.json`, `air.json`, `air-sparse.json` | Made-up Open-Meteo downloads, written by `make-fixtures.js` |
| `…/parity/expected/<Zone>.json` | What the web version gives, one file per time zone, written by `golden.js` |
| `shared/src/commonTest/kotlin/…/ParityTest.kt` | Runs the same cases through the Kotlin code and compares |

After changing a rule in `clock-wall.html`, or a case or fixture:

```sh
cd android
node tools/web-parity/golden.js          # rewrite the expected results from the web version
./gradlew :shared:jvmTest                # the Kotlin port must still match
```

`node tools/web-parity/golden.js --check` fails if the expected files are out of date (used in CI).
Node 18 or later; no npm packages.
