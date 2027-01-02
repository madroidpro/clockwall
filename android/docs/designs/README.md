# Designs

Artboards exported from the design canvas (see `canvas.json` for titles and placement).
Layouts A–H and the overlays are drawn at 1366×768 (the Surface); the Android screens at 1280×800.
The design tool's runtime is left out, so these pages open as static HTML reference, not live.

Built in phase 2 as App mode: A–H, week view, to-do list, weather view, Settings.
I, J, K, H1a and H1b are explorations; the app follows what `ClockWall/clock-wall.html` implements.

Timer: `Timer*.dc.html`. An Android-only tool: Timer sits beside Settings on the tap bar, presets or a custom time,
a running indicator on the wall, a full view, and a chiming "Time's up" screen. Built with 3A, the corner chip;
3B (top bar) is kept for reference. The motion is in the CSS, so open the files in a browser to see it.

Colour per family member (proposal, for review): `People*.dc.html`. Each person gets their own secret calendar link,
a colour from eight, and their initial. Events show a colour bar and initials on the wall, in the week view (where
the names also filter) and on the big layouts. The family calendar stays as it is today. Set up on Android in
Settings → Calendar or with one QR code; on Windows, one line per person in the calendar link file.

Medicine schedule (proposal, for review): `Med*.dc.html`. Medicines are added on the tablet, each with whose it is
(the People colours), a dose, times each day, which days and for how long. At dose time the wall shows a reminder
card and a chime, the event strip leads with an amber "Due now" card, and Medicines (Today, Week, All medicines)
ticks doses off. Everything stays on the tablet: no account, no upload, not in backups.
