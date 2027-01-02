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

Medicine schedule (proposal, for review, Android only): `Med*.dc.html`. The page is called Healthcare. Medicines are
added on the tablet in four short steps (who, what, when, how long) ending on a plain-English summary, or from any
phone as a repeating Google Calendar event whose title starts with 💊 ("💊 Sam: Cough syrup 5 ml"). At dose time the
wall shows a reminder card with one chime, and the event strip leads with an amber "Due now" card. Ticks stay on
the tablet: no account, no upload, not in backups.

Meal plan (built, Android only): `Meal*.dc.html`. The big layouts show the next meal in the chip spot rather than under Next up. A week of breakfast, lunch and dinner, with a
"Dinner tonight" card leading the event strip. Adding is built around how families really cook: favourites first as
big tiles (one tap), a Quick row for leftovers, takeaway, eating out or no meal, a repeat-every-week switch, Copy last
week, and Fill the gaps, which proposes dishes for empty meals from the household's own favourites on the tablet (no
AI service, nothing sent). Meals can also be planned from a phone as Google Calendar events whose title starts with 🍽
("🍽 Dinner: Pizza night").

Food balance for the meal plan (built, Android only; the picker's plates you've had are remembered by themselves rather than saved by name): `MealBalance*.dc.html`, `MealPlate`, `MealDish`.
Made for a South Indian household: a meal is a plate (rice, sambar, rasam, poriyal, curd), built by tapping items
grouped the way the meal is put together. Each dish has food groups after ICMR-NIN's My Plate for Indians (greens and
millets called out), guessed from a South Indian word list and confirmed once. The week shows coloured dots per meal
and a plain-words balance strip; Fill the gaps can lean towards what the week is short of. Groups, not grams: a
nudge, not diet advice. The dish list follows the wall's location (South Indian for the southern states).

Light and dark pages (proposal, for review, Android only): `ThemeSettings*.dc.html`, `Light*.dc.html`. Settings →
Clock & night gets an Appearance choice: light by day and dark at night (the default, using the night hours), the
tablet's own setting, always light or always dark. It changes Settings and the pages over the wall (week, month, to-do,
weather, Healthcare, Meals, the timer's screens); the wall's sky or photos and its dark-glass panels stay as they are.
In light, the accent mint becomes a deeper green (#2f7d6b) and amber and coral darken, so text keeps its contrast.
