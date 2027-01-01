package com.madroid.clockwall.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.data.DisplayMode
import com.madroid.clockwall.model.Location
import com.madroid.clockwall.repo.Endpoints
import com.madroid.clockwall.setup.ScanPanel
import com.madroid.clockwall.setup.SetupPayload
import com.madroid.clockwall.ui.common.Button
import com.madroid.clockwall.ui.common.C
import com.madroid.clockwall.ui.common.DesignScreen
import com.madroid.clockwall.ui.common.Field
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.LocationPicker
import com.madroid.clockwall.ui.common.Note
import com.madroid.clockwall.ui.common.style
import com.madroid.clockwall.ui.wall.tap
import com.madroid.clockwall.kiosk.PinChooser
import com.madroid.clockwall.system.SystemStatus

/** What setup changes. Each step saves as it goes, so leaving half-way loses nothing. */
interface SetupCallbacks {
    fun setMode(mode: DisplayMode)
    fun setCalendarUrl(url: String)
    fun setLocation(location: Location)
    fun setPin(pin: String)
    fun finish()
}

/** What setup shows about the current settings. */
data class SetupState(
    val mode: DisplayMode,
    val hasCalendar: Boolean,
    val location: Location?,
    val system: SystemStatus = SystemStatus(),
)

/**
 * First-run setup, as in the designs: 1 choose a mode, 2 scan the setup QR code (or type it in),
 * 3 set the location, then (for Kiosk) 4 choose a PIN, and last, all set.
 */
@Composable
fun SetupScreen(
    state: SetupState,
    cb: SetupCallbacks,
    initialStep: Int = 1,
    scanner: @Composable (Modifier, (SetupPayload) -> Unit) -> Unit = { m, f -> ScanPanel(f, m) },
) {
    var step by rememberSaveable { mutableStateOf(initialStep) }
    val kiosk = state.mode == DisplayMode.KIOSK
    val total = if (kiosk) 5 else 4
    if (step > total) step = total
    DesignScreen {
        val px = LocalPx.current
        Column(Modifier.fillMaxSize().padding(horizontal = px.dp(64), vertical = px.dp(48))) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText("Set up ClockWall · Step $step of $total", Modifier.weight(1f), style(18, C.muted))
                Row(horizontalArrangement = Arrangement.spacedBy(px.dp(8))) {
                    (1..total).forEach { i ->
                        Box(Modifier.width(px.dp(if (i == step) 28 else 10)).height(px.dp(10)).clip(RoundedCornerShape(50))
                            .background(if (i == step) C.mint else Color(0xFF2F4452)))
                    }
                }
            }
            when (step) {
                1 -> ModeStep(state, cb) { step = 2 }
                2 -> CalendarStep(state, cb, scanner, back = { step = 1 }, next = { step = 3 })
                3 -> LocationStep(state, cb, back = { step = 2 }, next = { step = 4 })
                4 -> if (kiosk) PinStep(state, cb, back = { step = 3 }, next = { step = 5 }) else DoneStep(state, cb, back = { step = 3 })
                else -> DoneStep(state, cb, back = { step = total - 1 })
            }
        }
    }
}

@Composable
private fun Title(text: String, sub: String? = null) {
    val px = LocalPx.current
    BasicText(text, Modifier.padding(top = px.dp(18), bottom = px.dp(6)), style(40, weight = FontWeight.Medium))
    if (sub != null) BasicText(sub, style = style(20, C.muted))
}

@Composable
private fun NavRow(back: (() -> Unit)?, nextLabel: String = "Next", nextEnabled: Boolean = true, next: () -> Unit) {
    val px = LocalPx.current
    Row(Modifier.fillMaxWidth().padding(top = px.dp(28)), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) Button("Back", primary = false, onClick = back)
        Spacer(Modifier.weight(1f))
        Button(nextLabel, enabled = nextEnabled, onClick = next)
    }
}

// ---------- 1: mode ----------

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ModeStep(state: SetupState, cb: SetupCallbacks, next: () -> Unit) {
    val px = LocalPx.current
    Title("How will this tablet be used?", "You can change this any time in Settings.")
    Row(Modifier.fillMaxWidth().padding(top = px.dp(32)).weight(1f), horizontalArrangement = Arrangement.spacedBy(px.dp(24))) {
        ModeCard("App", "Simplest", "Open ClockWall like any other app. The tablet stays free for everything else.", "Needs nothing.",
            selected = state.mode == DisplayMode.APP, enabled = true) { cb.setMode(DisplayMode.APP) }
        ModeCard("Home screen", "Recommended", "ClockWall is the home app. Home returns here, and it starts by itself after a restart.",
            "Needs one tap in Android's home-app chooser at the end of setup.", selected = state.mode == DisplayMode.HOME, enabled = true) { cb.setMode(DisplayMode.HOME) }
        val owner = state.system.isDeviceOwner
        ModeCard("Kiosk", if (owner) "Most locked down" else "Needs adb first", "Locked to ClockWall. No notifications, status bar or lock screen. Leave with a secret gesture and PIN.",
            if (owner) "ClockWall is device owner, so this is ready. You'll choose a PIN." else "Needs a one-time adb command on a reset tablet. See Settings → Display mode.",
            selected = state.mode == DisplayMode.KIOSK, enabled = owner) { cb.setMode(DisplayMode.KIOSK) }
    }
    NavRow(back = null, next = next)
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ModeCard(
    title: String, tag: String, body: String, needs: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit,
) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(18))
    Column(
        Modifier.weight(1f).fillMaxHeight().alpha(if (enabled) 1f else 0.6f).clip(shape).background(Color(0xFF152430))
            .border(if (selected) 2.dp else 1.dp, if (selected) C.mint else Color(0xFF2F4452), shape)
            .tap { if (enabled) onClick() }.padding(px.dp(28)),
        verticalArrangement = Arrangement.spacedBy(px.dp(14)),
    ) {
        BasicText(
            tag,
            Modifier.clip(RoundedCornerShape(px.dp(8))).background(if (selected) C.mint else Color(0xFF22323D)).padding(horizontal = px.dp(10), vertical = px.dp(4)),
            style(15, if (selected) C.onMint else C.navText),
        )
        BasicText(title, style = style(28, weight = FontWeight.Medium))
        BasicText(body, style = style(18, C.navText))
        Spacer(Modifier.weight(1f))
        BasicText(needs, style = style(16, C.muted))
    }
}

// ---------- 2: calendar (and location) from the QR code ----------

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.CalendarStep(
    state: SetupState,
    cb: SetupCallbacks,
    scanner: @Composable (Modifier, (SetupPayload) -> Unit) -> Unit,
    back: () -> Unit,
    next: () -> Unit,
) {
    val px = LocalPx.current
    var typing by rememberSaveable { mutableStateOf(false) }
    var scanned by remember { mutableStateOf<SetupPayload?>(null) }
    Title("Add your calendar and location")
    Row(Modifier.fillMaxWidth().padding(top = px.dp(32)).weight(1f), horizontalArrangement = Arrangement.spacedBy(px.dp(48))) {
        if (!typing) {
            scanner(Modifier.width(px.dp(520)).fillMaxHeight()) { p ->
                scanned = p
                p.calendarUrl?.let(cb::setCalendarUrl)
                p.location?.let(cb::setLocation)
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
            val done = scanned
            when {
                done != null -> {
                    BasicText("Got it from the QR code:", style = style(22))
                    Check(if (done.calendarUrl != null) "Calendar saved, encrypted on this tablet" else "No calendar in this code", done.calendarUrl != null)
                    Check(done.location?.let { "Location: ${it.place.ifEmpty { "${it.latitude}, ${it.longitude}" }}" } ?: "No location in this code", done.location != null)
                }
                typing -> TypeCalendar(state, cb) { typing = false }
                else -> {
                    listOf(
                        "On your laptop, open android/setup-qr/index.html from the ClockWall download. It works offline.",
                        "Paste your calendar's secret iCal link and pick your city.",
                        "Hold this tablet up to the QR code it shows.",
                    ).forEachIndexed { i, t ->
                        Row(Modifier.padding(bottom = px.dp(14))) {
                            BasicText("${i + 1}.", Modifier.width(px.dp(28)), style(21))
                            BasicText(t, style = style(21))
                        }
                    }
                    if (state.hasCalendar) Check("A calendar is already saved", true)
                }
            }
            Box(Modifier.padding(top = px.dp(14))) {
                Note("The link is saved encrypted on this tablet only. It's never sent anywhere except to Google Calendar to fetch your events.")
            }
            if (done == null && !typing) {
                Row(Modifier.padding(top = px.dp(20)), horizontalArrangement = Arrangement.spacedBy(px.dp(14))) {
                    Button("Type it in instead", primary = false) { typing = true }
                    Button("Skip for now", primary = false, onClick = next)
                }
            }
        }
    }
    NavRow(back = back, nextEnabled = scanned != null || state.hasCalendar, next = next)
}

@Composable
private fun Check(text: String, ok: Boolean) {
    val px = LocalPx.current
    Row(Modifier.padding(top = px.dp(12)), verticalAlignment = Alignment.CenterVertically) {
        BasicText(if (ok) "✓" else "–", Modifier.width(px.dp(32)), style(22, if (ok) C.mint else C.muted))
        BasicText(text, style = style(20, if (ok) C.text else C.muted))
    }
}

@Composable
private fun TypeCalendar(state: SetupState, cb: SetupCallbacks, back: () -> Unit) {
    val px = LocalPx.current
    val entry = rememberTextFieldState()
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(entry) { snapshotFlow { entry.text }.collect { error = null } }
    BasicText("Secret address in iCal format", Modifier.padding(bottom = px.dp(8)), style(22))
    BasicText(
        "In Google Calendar on a computer: Settings → your calendar → Integrate calendar → Secret address in iCal format.",
        Modifier.padding(bottom = px.dp(12)), style(17, C.muted),
    )
    Field(entry, "https://calendar.google.com/calendar/ical/…/basic.ics", secret = true, keyboard = KeyboardType.Uri)
    error?.let { BasicText(it, Modifier.padding(top = px.dp(8)), style(16, C.error)) }
    if (saved || state.hasCalendar) Check("Calendar saved, encrypted on this tablet", true)
    Row(Modifier.padding(top = px.dp(14)), horizontalArrangement = Arrangement.spacedBy(px.dp(14))) {
        Button("Save", enabled = entry.text.isNotBlank()) {
            val t = entry.text.toString().trim()
            if (!Endpoints.isCalendarUrl(t)) error = "That isn't a Google Calendar secret address. It starts with https://calendar.google.com/calendar/ical/ and ends with .ics."
            else { cb.setCalendarUrl(t); entry.clearText(); saved = true }
        }
        Button("Scan a QR code instead", primary = false, onClick = back)
    }
}

// ---------- 3: location ----------

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.LocationStep(state: SetupState, cb: SetupCallbacks, back: () -> Unit, next: () -> Unit) {
    val px = LocalPx.current
    var changing by remember { mutableStateOf(false) }
    Title("Where is this tablet?", "For the weather, and for sunrise and sunset in the scenes.")
    Column(Modifier.fillMaxWidth(0.62f).padding(top = px.dp(32)).weight(1f).verticalScroll(rememberScrollState())) {
        val loc = state.location
        if (loc != null && !changing) {
            Check("${loc.place.ifEmpty { "Your location" }} (${Endpoints.coord(loc.latitude)}, ${Endpoints.coord(loc.longitude)})", true)
            Box(Modifier.padding(top = px.dp(18))) { Button("Change", primary = false) { changing = true } }
        } else {
            LocationPicker(onPick = { cb.setLocation(it); changing = false })
        }
        Box(Modifier.padding(top = px.dp(20))) {
            Note("Only the location, rounded to about 10 metres, is sent to Open-Meteo for the forecast. Without one, ClockWall shows no weather and uses a standard sunrise and sunset.")
        }
    }
    NavRow(back = back, nextLabel = if (state.location == null) "Skip" else "Next", next = next)
}

// ---------- 4 (Kiosk only): the PIN ----------

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.PinStep(state: SetupState, cb: SetupCallbacks, back: () -> Unit, next: () -> Unit) {
    val px = LocalPx.current
    val set = state.system.pinLength != null
    var changing by remember { mutableStateOf(!set) }
    Title("Choose a PIN for leaving kiosk", "Hold the top-left corner for 5 seconds, then type it.")
    Row(Modifier.fillMaxWidth().padding(top = px.dp(12)).weight(1f), horizontalArrangement = Arrangement.spacedBy(px.dp(64))) {
        Box(Modifier.width(px.dp(420))) {
            if (changing) PinChooser(onChosen = { cb.setPin(it); changing = false }, onCancel = if (set) ({ changing = false }) else null, compact = true)
            else Column {
                Check("PIN saved (${state.system.pinLength} digits)", true)
                Box(Modifier.padding(top = px.dp(18))) { Button("Choose another", primary = false) { changing = true } }
            }
        }
        Column(Modifier.weight(1f)) {
            Note("If you forget the PIN, the only way out of kiosk is adb or a factory reset. Write it down somewhere safe.")
            BasicText("The PIN is kept only as a salted hash, never as the digits. After 5 wrong tries it waits 30 seconds, doubling each time.",
                Modifier.padding(top = px.dp(16)), style(17, C.muted))
        }
    }
    NavRow(back = back, nextEnabled = set && !changing, next = next)
}

// ---------- last: done ----------

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.DoneStep(state: SetupState, cb: SetupCallbacks, back: () -> Unit) {
    val px = LocalPx.current
    Title("All set", "Here's how ClockWall is set up. Tap the wall any time for Settings.")
    Column(Modifier.padding(top = px.dp(24)).weight(1f).fillMaxWidth(0.7f)) {
        Check(when (state.mode) {
            DisplayMode.APP -> "Runs as an app"
            DisplayMode.HOME -> "Becomes the home app: pick ClockWall in the list that opens next"
            DisplayMode.KIOSK -> "Locks into kiosk mode. To leave, hold the top-left corner for 5 seconds"
        }, true)
        Check(if (state.hasCalendar) "Calendar saved, encrypted on this tablet" else "No calendar yet: add it in Settings → Calendar", state.hasCalendar)
        Check(state.location?.let { "Weather for ${it.place.ifEmpty { "your location" }}" } ?: "No location yet: the wall shows no weather", state.location != null)
        Box(Modifier.padding(top = px.dp(24))) {
            Note("If this tablet no longer gets Android security updates, keep it on a guest Wi-Fi network, away from your other devices. The README's \"Security\" section explains why.")
        }
    }
    NavRow(back = back, nextLabel = "Start ClockWall", next = cb::finish)
}
