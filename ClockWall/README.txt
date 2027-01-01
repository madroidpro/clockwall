ClockWall - quick setup (everything runs on the tablet itself)
Full guide: https://github.com/madroidpro/clockwall

1. Copy this ClockWall folder to C:\ on the tablet, so it is C:\ClockWall.
   Don't run it from the USB drive.
2. Open calendar-url.txt in Notepad, replace the line with your Google
   Calendar "Secret address in iCal format", and save.
3. Right-click install-schedule.bat and choose "Run as administrator".
   It runs the updater every 5 minutes (battery each time, calendar and
   weather every 15 minutes, air quality hourly), adds the clock to startup,
   and shows the first result. You only need to run it once.
4. Open clock-wall.html and press F11.

A colour per person: under the family address in calendar-url.txt, add a
line per person (up to 6) with their own calendar's secret address:
  Alex: https://calendar.google.com/calendar/ical/.../basic.ics
  Sam (teal): https://calendar.google.com/calendar/ical/.../basic.ics
Their events get their initial and colour. Family-calendar events titled
"Alex: ..." count as Alex's too (Settings > Calendar to turn that off).

Weather: set your location in weather-location.txt (Bengaluru by default).
The same location is used for the rain alert and air quality (AQI).
Weather and air quality data by Open-Meteo.com (CC BY 4.0).

Photos: without any, the wall shows six built-in scenes. To use your own,
put them in C:\ClockWall\photos and list them in photos.js, e.g.
   var PHOTOS=["photos/a.jpg","photos/b.jpg"];

Settings > Calendar > Update now fetches the latest events and weather right away.
The first time, the browser may ask whether to open the link: allow it.

If events don't appear, open update-log.txt to see the last update result.

SECURITY
This Windows build gets no security updates, so keep it locked down:
- Right-click lock-down.bat and choose "Run as administrator". It blocks all
  incoming connections, turns off file sharing and SMB 1, and sets networks
  to Public. Restart afterwards. undo-lock-down.bat reverses the main parts.
- Put the tablet on your router's guest Wi-Fi, and don't use it for browsing
  or sign into any accounts on it.
- The update task runs as SYSTEM, straight from this folder. After editing
  update-calendar.ps1, there's nothing to re-run: the next update uses it.

To remove the calendar task later, run this as administrator:
   schtasks /Delete /TN "ClockWall Calendar" /F
