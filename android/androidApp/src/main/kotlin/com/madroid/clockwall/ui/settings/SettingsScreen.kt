package com.madroid.clockwall.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.data.DisplayMode
import com.madroid.clockwall.data.SceneMode
import com.madroid.clockwall.data.SettingsStore
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.model.CountdownMode
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.repo.Endpoints
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.scenes.Scenes
import com.madroid.clockwall.ui.theme.Inter
import com.madroid.clockwall.ui.wall.tap

import com.madroid.clockwall.ui.common.*
import com.madroid.clockwall.ui.common.LocationPicker
import com.madroid.clockwall.kiosk.Kiosk
import com.madroid.clockwall.system.SystemStatus
/** Settings actions that reach beyond the settings themselves. */
interface SettingsCallbacks {
    fun back()
    fun update(change: (WallSettings) -> WallSettings)
    fun setCalendarUrl(url: String?)
    fun syncNow()
    fun previewNight()
    fun pickPhotoFolder()
    fun openLicenses()
    /** App, Home screen or Kiosk. The activity asks for the PIN or opens Android's settings where that's needed. */
    fun chooseMode(to: DisplayMode)
    fun openHomeSettings()
    fun openScreenSaverSettings()
    /** Asks for the PIN, then offers the ways out of kiosk. */
    fun leaveKiosk()
    /** Asks for the current PIN, then a new one. */
    fun changePin()
    /** Ends a "Leave kiosk for 10 minutes" early. */
    fun lockNow()
    /** Opens the camera to read a code from android/setup-qr/index.html. */
    fun scanQr()
    /** Adds ([id] null) or changes a person. [url]: null keeps their calendar link, "" unlinks it. */
    fun savePerson(id: String?, name: String, color: Int, url: String?) {}
    /** Removes a person, their link and their downloaded calendar. */
    fun removePerson(id: String) {}
    /** Opens the camera for a person's calendar link; saves them with [name] and [color] once it's read. */
    fun scanPersonQr(id: String?, name: String, color: Int) {}
    /** Healthcare: adds or changes a medicine, or removes one. */
    fun saveMedicine(m: com.madroid.clockwall.health.Medicine) {}
    fun removeMedicine(id: String) {}
    /** Meal plan: adds, renames or hides a favourite dish ([old] is its name before). */
    fun saveDish(old: String?, dish: com.madroid.clockwall.meals.Dish) {}
    /** Runs [then] once changing medicines is allowed: at once, or after the PIN in kiosk. */
    fun guardEdit(then: () -> Unit) { then() }
}

enum class Section(val title: String, val sub: String) {
    MODE("Display mode", "How ClockWall runs on this tablet"),
    LAYOUT("Layout", "What the wall shows, and how big"),
    CLOCK("Clock & night", "Time format, night dimming, the battery badge and how the pages look"),
    CALENDAR("Calendar", "Your Google Calendar's secret address, and countdowns"),
    TODOS("To-dos", "A to-do list from an event in your calendar"),
    MEDICINES("Medicines", "Healthcare: dose reminders, quick-pick times and the medicine list"),
    MEALS("Meals", "The week's meal plan: the wall card, meals and favourites"),
    WEATHER("Weather", "Forecast, rain alert and air quality for your area"),
    PHOTOS("Photos", "Your pictures, or the built-in scenes"),
    ABOUT("About", "Version, data sources and privacy"),
}

@Composable
fun SettingsScreen(s: WallState, syncing: Boolean, cb: SettingsCallbacks, initial: Section = Section.MODE, system: SystemStatus = SystemStatus()) {
    var section by rememberSaveable { mutableStateOf(initial) }
    // Healthcare's wizard takes the whole screen while it's open; Medicine(null) = adding.
    var medWizard by remember { mutableStateOf<Pair<Boolean, com.madroid.clockwall.health.Medicine?>?>(null) }
    Box(Modifier.fillMaxSize()) {
    BoxWithConstraints(Modifier.fillMaxSize().background(C.bg)) {
        val px = Px(maxWidth.value / 1280f, LocalDensity.current)
        CompositionLocalProvider(LocalPx provides px) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(px.dp(300)).fillMaxHeight().background(C.nav).padding(horizontal = px.dp(24), vertical = px.dp(40))) {
                    Row(Modifier.padding(start = px.dp(8), bottom = px.dp(24)), verticalAlignment = Alignment.CenterVertically) {
                        Button("Back", primary = false, small = true, onClick = cb::back)
                        Spacer(Modifier.width(px.dp(12)))
                        BasicText("Settings", style = style(28, weight = FontWeight.Medium))
                    }
                    Section.entries.forEach { sec ->
                        val on = sec == section
                        BasicText(
                            sec.title,
                            Modifier.padding(vertical = px.dp(2)).fillMaxWidth().clip(RoundedCornerShape(px.dp(12)))
                                .background(if (on) C.navOn else Color.Transparent).tap { section = sec }
                                .padding(horizontal = px.dp(20), vertical = px.dp(14)),
                            style(20, if (on) Color.White else C.navText),
                        )
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = px.dp(56), vertical = px.dp(44))) {
                    BasicText(section.title, style = style(34, weight = FontWeight.Medium))
                    BasicText(section.sub, Modifier.padding(top = px.dp(6), bottom = px.dp(14)), style(18, C.muted))
                    val st = s.settings
                    when (section) {
                        Section.MODE -> ModeSection(st, system, cb)
                        Section.LAYOUT -> LayoutSection(st, cb)
                        Section.CLOCK -> ClockSection(s, cb)
                        Section.CALENDAR -> CalendarSection(s, syncing, cb)
                        Section.TODOS -> TodoSection(s, cb)
                        Section.MEDICINES -> MedicineSection(s, cb) { m -> medWizard = true to m }
                        Section.MEALS -> MealSection(s, cb)
                        Section.WEATHER -> WeatherSection(s, cb)
                        Section.PHOTOS -> PhotoSection(st, cb)
                        Section.ABOUT -> AboutSection(cb)
                    }
                }
            }
        }
    }
    // Healthcare's wizard: a card over Settings, as over the wall.
    medWizard?.let { (_, m) ->
        com.madroid.clockwall.ui.health.MedicineWizard(
            s, m,
            onSave = { cb.saveMedicine(it); medWizard = null },
            onDelete = m?.let { med -> { cb.removeMedicine(med.id); medWizard = null } },
            onClose = { medWizard = null },
        )
    }
    }
}

// ---------- sections ----------

@Composable
private fun ModeSection(st: WallSettings, system: SystemStatus, cb: SettingsCallbacks) {
    val px = LocalPx.current
    val mode = st.displayMode
    val kioskOn = mode == DisplayMode.KIOSK
    ChoiceRow("App", "A normal app. Open it yourself after a restart.", mode == DisplayMode.APP,
        onClick = { if (mode != DisplayMode.APP) cb.chooseMode(DisplayMode.APP) })
    ChoiceRow("Home screen", "ClockWall is the home app. Home returns here, and it starts after a restart. Change it back in Android's settings.",
        mode == DisplayMode.HOME, onClick = { if (mode != DisplayMode.HOME) cb.chooseMode(DisplayMode.HOME) }) {
        if (mode == DisplayMode.HOME) {
            if (system.isDefaultHome) {
                BasicText("✓  ClockWall is the home app", Modifier.padding(top = px.dp(12)), style(17, C.mint))
            } else {
                BasicText("Not the home app yet: pick ClockWall in Android's home-app list.", Modifier.padding(top = px.dp(12)), style(17, C.navText))
                Box(Modifier.padding(top = px.dp(10))) { Button("Choose the home app", small = true, onClick = cb::openHomeSettings) }
            }
        }
    }
    ChoiceRow("Kiosk", "Locked to ClockWall: no notifications, status bar or lock screen. Leave by holding the top-left corner for 5 seconds, then the PIN.",
        kioskOn, enabled = system.isDeviceOwner || kioskOn, onClick = { if (!kioskOn) cb.chooseMode(DisplayMode.KIOSK) }) {
        when {
            !system.isDeviceOwner && !kioskOn -> Note("To enable: factory-reset the tablet, skip adding a Google account, install ClockWall, then run", Kiosk.ADB_COMMAND)
            !system.isDeviceOwner -> BasicText("ClockWall is no longer device owner, so kiosk can't lock the tablet. Choose another mode.",
                Modifier.padding(top = px.dp(12)), style(17, C.error))
            kioskOn -> {
                val paused = system.kioskPausedUntil > System.currentTimeMillis()
                BasicText(if (paused) "Kiosk is paused and locks again by itself within 10 minutes." else "✓  ClockWall is device owner",
                    Modifier.padding(top = px.dp(12)), style(17, C.mint))
                Row(Modifier.padding(top = px.dp(10)), horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
                    if (paused) Button("Lock now", small = true, onClick = cb::lockNow)
                    else Button("Leave kiosk…", primary = false, small = true, onClick = cb::leaveKiosk)
                    Button("Change the PIN", primary = false, small = true, onClick = cb::changePin)
                }
            }
            else -> BasicText(if (system.pinLength == null) "✓  ClockWall is device owner, so kiosk is available. You'll choose a PIN first."
                else "✓  ClockWall is device owner, so kiosk is available. Your PIN is set.",
                Modifier.padding(top = px.dp(12)), style(17, C.mint))
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = px.dp(18)), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText("Show as screen saver while charging", style = style(22))
            BasicText("Pick ClockWall in Android's screen saver settings", Modifier.padding(top = px.dp(4)), style(17, C.muted))
        }
        Button("Open", primary = false, small = true, onClick = cb::openScreenSaverSettings)
    }
    Divider()
    ToggleRow("Keep the screen on", "While ClockWall is showing, the screen doesn't turn off by itself.", st.keepScreenOn) { v -> cb.update { it.copy(keepScreenOn = v) } }
}

private val LAYOUT_NAMES = mapOf(
    Layout.A to "Bottom band", Layout.B to "Next up only", Layout.C to "Week strip with weather", Layout.D to "Left column",
    Layout.E to "One big next-up", Layout.F to "Big list, three events", Layout.G to "Rotating spotlight", Layout.H to "Three big tiles",
)

@Composable
private fun LayoutSection(st: WallSettings, cb: SettingsCallbacks) {
    val px = LocalPx.current
    BasicText("Standard", Modifier.padding(top = px.dp(8)), style(17, C.mint))
    Layout.entries.filter { !it.isBig }.forEach { l ->
        ChoiceRow("${l.letter.uppercase()} · ${LAYOUT_NAMES[l]}", null, st.layout == l, onClick = { cb.update { it.copy(layout = l) } })
    }
    BasicText("Big text, readable from across the room", Modifier.padding(top = px.dp(18)), style(17, C.mint))
    Layout.entries.filter { it.isBig }.forEach { l ->
        ChoiceRow("${l.letter.uppercase()} · ${LAYOUT_NAMES[l]}", null, st.layout == l, onClick = { cb.update { it.copy(layout = l) } })
    }
    Note("Tap the events on the wall to see the whole week.")
}

internal fun hourLabel(h: Int, h24: Boolean): String =
    if (h24) (if (h < 10) "0$h" else "$h") + ":00" else "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "am" else "pm"}"

@Composable
private fun ClockSection(s: WallState, cb: SettingsCallbacks) {
    val st = s.settings
    AppearanceBlock(s, cb)
    ToggleRow("24-hour clock", null, st.h24) { v -> cb.update { it.copy(h24 = v) } }
    ToggleRow("Dim at night", "At night the photos fade out and everything on screen turns dim.", st.nightOn) { v -> cb.update { it.copy(nightOn = v) } }
    if (st.nightOn) {
        StepRow("Start dimming", hourLabel(st.nightFrom, st.h24), { cb.update { it.copy(nightFrom = (it.nightFrom + 23) % 24) } }, { cb.update { it.copy(nightFrom = (it.nightFrom + 1) % 24) } })
        StepRow("Back to photos", hourLabel(st.nightTo, st.h24), { cb.update { it.copy(nightTo = (it.nightTo + 23) % 24) } }, { cb.update { it.copy(nightTo = (it.nightTo + 1) % 24) } })
        val px = LocalPx.current
        Row(Modifier.padding(vertical = px.dp(14)), verticalAlignment = Alignment.CenterVertically) {
            BasicText("Try it for 10 seconds", Modifier.weight(1f), style(22))
            Button("Preview night", primary = false, onClick = cb::previewNight)
        }
        Divider()
    }
    ToggleRow("Show the battery", "On the big layouts it shows only when the tablet is unplugged.", st.showBattery) { v -> cb.update { it.copy(showBattery = v) } }
    Status(s.status.battery)
}

@Composable
private fun CalendarSection(s: WallState, syncing: Boolean, cb: SettingsCallbacks) {
    val px = LocalPx.current
    val st = s.settings
    ToggleRow("Show this week's events", null, st.showEvents) { v -> cb.update { it.copy(showEvents = v) } }
    ToggleRow(
        "Swipe right to open the calendar",
        "Swipe from left to right anywhere on the wall to see this month. If the tablet uses gesture navigation, start a little away from the screen's left edge.",
        st.swipeCalendar,
    ) { v -> cb.update { it.copy(swipeCalendar = v) } }
    Status(s.status.calendar)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Button(if (syncing) "Updating…" else "Update now", enabled = !syncing, onClick = cb::syncNow)
        s.status.lastSync?.let { BasicText(it.lines.joinToString(" · "), Modifier.padding(start = px.dp(16)).weight(1f), style(15, C.muted), maxLines = 2) }
    }
    BasicText("Secret iCal address", Modifier.padding(top = px.dp(28), bottom = px.dp(8)), style(22))
    val entry = rememberTextFieldState()
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(entry) { snapshotFlow { entry.text }.collect { error = null } }
    if (s.status.hasCalendarUrl) {
        BasicText("A secret address is saved, encrypted on this tablet. Paste a new one to replace it.", Modifier.padding(bottom = px.dp(10)), style(17, C.muted))
    }
    Field(entry, "https://calendar.google.com/calendar/ical/…/basic.ics", secret = true, keyboard = KeyboardType.Uri)
    error?.let { BasicText(it, Modifier.padding(top = px.dp(8)), style(16, C.error)) }
    Row(Modifier.padding(top = px.dp(12)), horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
        Button("Save", enabled = entry.text.isNotBlank()) {
            val t = entry.text.toString().trim()
            if (!Endpoints.isCalendarUrl(t)) {
                error = "That isn't a Google Calendar secret address. In Google Calendar, open the calendar's settings and copy \"Secret address in iCal format\"."
            } else { cb.setCalendarUrl(t); entry.clearText() }
        }
        if (s.status.hasCalendarUrl) Button("Remove", primary = false) { cb.setCalendarUrl(null); entry.clearText() }
        Button("Scan a QR code", primary = false, onClick = cb::scanQr)
    }
    Note("The address is a secret: anyone with it can read your calendar. It stays on this tablet, is never shown again, and is used only to download the calendar from calendar.google.com.")

    PeopleBlock(s, cb)

    BasicText("Countdowns", Modifier.padding(top = px.dp(28)), style(22))
    ChoiceRow("Events marked with *", "Start a title with * in Google Calendar, like *Gran's birthday. The * isn't shown on the wall.", st.countdownMode == CountdownMode.MARK, onClick = { cb.update { it.copy(countdownMode = CountdownMode.MARK) } })
    ChoiceRow("All all-day events", null, st.countdownMode == CountdownMode.ALL_DAY, onClick = { cb.update { it.copy(countdownMode = CountdownMode.ALL_DAY) } })
    ChoiceRow("Nothing (off)", null, st.countdownMode == CountdownMode.OFF, onClick = { cb.update { it.copy(countdownMode = CountdownMode.OFF) } })
    Note("Countdowns look up to 90 days ahead.")
}

@Composable
private fun TodoSection(s: WallState, cb: SettingsCallbacks) {
    ToggleRow("Show to-dos", null, s.settings.showTodos) { v -> cb.update { it.copy(showTodos = v) } }
    Status(if (s.todo.open.isEmpty() && s.todo.done.isEmpty()) "No to-do items found in the calendar." else "${s.todo.open.size} left, ${s.todo.done.size} done.")
    Note("Add an all-day event called To-do to the wall calendar, set it to repeat daily, and put one item per line in its description, like * Bring milk. Edit all events in the series when you change it. Ticks are kept on this tablet only.")
}

@Composable
private fun WeatherSection(s: WallState, cb: SettingsCallbacks) {
    val px = LocalPx.current
    val st = s.settings
    ToggleRow("Show the weather", null, st.showWeather) { v -> cb.update { it.copy(showWeather = v) } }
    ToggleRow("Rain alert for the next 12 hours", null, st.showRain) { v -> cb.update { it.copy(showRain = v) } }
    ToggleRow("Air quality (AQI)", null, st.showAq) { v -> cb.update { it.copy(showAq = v) } }
    Status(s.status.weather)
    Status(s.status.air)
    BasicText("Location", Modifier.padding(top = px.dp(18), bottom = px.dp(8)), style(22))
    val loc = st.location
    var changing by remember(loc) { mutableStateOf(loc == null) }
    if (loc != null && !changing) {
        BasicText("${loc.place.ifEmpty { "Your location" }} (${Endpoints.coord(loc.latitude)}, ${Endpoints.coord(loc.longitude)})", style = style(20))
        Row(Modifier.padding(top = px.dp(12)), horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
            Button("Change", primary = false) { changing = true }
            Button("Clear", primary = false) { cb.update { it.copy(location = null) } }
        }
    } else {
        LocationPicker(onPick = { picked -> cb.update { it.copy(location = picked) } })
        Row(Modifier.padding(top = px.dp(12)), horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
            Button("Scan a QR code", primary = false, onClick = cb::scanQr)
            if (loc != null) Button("Keep ${loc.place.ifEmpty { "the current one" }}", primary = false) { changing = false }
        }
    }
    Note("Only the location, rounded to about 10 metres, is sent to api.open-meteo.com and air-quality-api.open-meteo.com. It also sets sunrise and sunset for the scenes when there's no forecast.")
}

private fun intervalLabel(ms: Long): String = when {
    ms < 60_000 -> "${ms / 1000} seconds"
    ms == 60_000L -> "1 minute"
    ms < 3_600_000 -> "${ms / 60_000} minutes"
    else -> "1 hour"
}

@Composable
private fun PhotoSection(st: WallSettings, cb: SettingsCallbacks) {
    val px = LocalPx.current
    Status(if (st.photoFolder == null) "Showing built-in scenes." else "Showing photos from the folder you picked. If it has no pictures, the built-in scenes show instead.")
    Row(horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
        Button(if (st.photoFolder == null) "Choose a folder" else "Choose another folder", onClick = cb::pickPhotoFolder)
        if (st.photoFolder != null) Button("Use built-in scenes", primary = false) { cb.update { it.copy(photoFolder = null) } }
    }
    BasicText("Built-in scenes", Modifier.padding(top = px.dp(28)), style(22))
    ChoiceRow("Follow the sun (one scene)", "One scene stays up, and its light, sun and moon follow the time of day.", st.sceneMode == SceneMode.SUN, onClick = { cb.update { it.copy(sceneMode = SceneMode.SUN) } })
    ChoiceRow("Rotate scenes", null, st.sceneMode == SceneMode.ROTATE, onClick = { cb.update { it.copy(sceneMode = SceneMode.ROTATE) } })
    if (st.sceneMode == SceneMode.SUN) {
        BasicText("Scene", Modifier.padding(top = px.dp(18), bottom = px.dp(8)), style(22))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(10)), verticalArrangement = Arrangement.spacedBy(px.dp(10))) {
            WallSettings.SCENE_PICKS.forEach { pick ->
                val label = if (pick == "daily") "A different one each day" else Scenes.NAMES[pick.toInt()]
                Button(label, primary = st.scenePick == pick, small = true) { cb.update { it.copy(scenePick = pick) } }
            }
        }
    }
    val i = WallSettings.INTERVALS.indexOf(st.intervalMs).coerceAtLeast(0)
    Box(Modifier.padding(top = px.dp(12))) {
        StepRow("Change the picture every", intervalLabel(st.intervalMs),
            { cb.update { it.copy(intervalMs = WallSettings.INTERVALS[(i - 1).coerceAtLeast(0)]) } },
            { cb.update { it.copy(intervalMs = WallSettings.INTERVALS[(i + 1).coerceAtMost(WallSettings.INTERVALS.lastIndex)]) } })
    }
    Note("Android's folder picker gives ClockWall access to that one folder only. New pictures added to it show up the next time round.")
}

@Composable
private fun AboutSection(cb: SettingsCallbacks) {
    val px = LocalPx.current
    Status("ClockWall ${com.madroid.clockwall.BuildConfig.VERSION_NAME}")
    Note("ClockWall talks to three places only, over HTTPS: calendar.google.com for your calendar, api.open-meteo.com for the forecast and air-quality-api.open-meteo.com for air quality. There's no account, no analytics and no ads. Nothing is backed up off the tablet.")
    Note("Weather data by Open-Meteo.com, under CC BY 4.0. Air quality uses India's national AQI scale, from 24-hour average PM2.5 and PM10.")
    Box(Modifier.padding(top = px.dp(16))) { Button("Open-source licences", primary = false, onClick = cb::openLicenses) }
}
