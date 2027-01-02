package com.madroid.clockwall

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.madroid.clockwall.data.DisplayMode
import com.madroid.clockwall.kiosk.Kiosk
import com.madroid.clockwall.kiosk.KioskExitActions
import com.madroid.clockwall.kiosk.KioskExitChoices
import com.madroid.clockwall.kiosk.PinChooserDialog
import com.madroid.clockwall.kiosk.PinPrompt
import com.madroid.clockwall.kiosk.cornerHold
import com.madroid.clockwall.system.HomeApp
import com.madroid.clockwall.system.SystemStatus
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.madroid.clockwall.tools.TimerState
import com.madroid.clockwall.ui.tools.TimerDone
import com.madroid.clockwall.ui.tools.TimerUi
import kotlinx.coroutines.launch
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.model.Location
import com.madroid.clockwall.ui.setup.ScanScreen
import com.madroid.clockwall.ui.setup.SetupCallbacks
import com.madroid.clockwall.ui.setup.SetupScreen
import com.madroid.clockwall.ui.setup.SetupState
import com.madroid.clockwall.photos.FolderPhotoSource
import com.madroid.clockwall.ui.WallViewModel
import com.madroid.clockwall.ui.settings.SettingsCallbacks
import com.madroid.clockwall.ui.settings.SettingsScreen
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import com.madroid.clockwall.ui.wall.tap

private enum class Screen { WALL, SETTINGS, SCAN, SCAN_PERSON, LICENCES }

/** The person whose calendar link is being scanned, as typed in their editor. */
private data class PersonDraft(val id: String?, val name: String, val color: Int)

/** What to do once the PIN has been typed correctly. */
private enum class AfterPin { EXIT_CHOICES, TO_APP, TO_HOME, CHANGE_PIN }

private sealed interface KioskDialog {
    data class AskPin(val then: AfterPin) : KioskDialog
    data object ExitChoices : KioskDialog
    data class NewPin(val thenKiosk: Boolean) : KioskDialog
    /** Healthcare: changing the medicine list in kiosk needs the PIN; ticking doses doesn't. */
    class PinThen(val run: () -> Unit) : KioskDialog
}

class MainActivity : ComponentActivity() {
    private val vm: WallViewModel by viewModels()
    private val graph get() = (application as ClockWallApp).graph
    private val kiosk by lazy { Kiosk(this) }

    /** Bumped on every resume and Home press, so what Android reports is read again. */
    private val resumed = MutableStateFlow(0)
    private val homePressed = MutableStateFlow(0)

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            // Keep read access to this one folder across restarts. No storage permission is involved.
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) {}
            vm.updateSettings { it.copy(photoFolder = uri.toString()) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent { App() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                combine(vm.state.filterNotNull().map { it.settings.displayMode to it.settings.setupDone }, graph.kiosk.pausedUntil, resumed) { m, p, _ -> Triple(m.first, m.second, p) }
                    .collectLatest { (mode, done, paused) ->
                        if (!done) return@collectLatest
                        applyMode(mode, paused)
                        // Lock again the moment a pause runs out while ClockWall is in front.
                        val left = paused - System.currentTimeMillis()
                        if (mode == DisplayMode.KIOSK && left > 0) { delay(left + 500); applyMode(mode, paused) }
                    }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumed.value++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePressed.value++
    }

    /** Puts the chosen mode in force: the home alias, and in Kiosk the device-owner policies and lock task. */
    private suspend fun applyMode(mode: DisplayMode, pausedUntil: Long) {
        val applied = graph.kiosk.applied.first()
        when (mode) {
            DisplayMode.APP, DisplayMode.HOME -> {
                if (applied) { kiosk.release(this); graph.kiosk.setApplied(false) }
                setHomeEntry(mode == DisplayMode.HOME)
            }
            DisplayMode.KIOSK -> when {
                !kiosk.isDeviceOwner -> HomeApp.setEnabled(this, true)
                System.currentTimeMillis() < pausedUntil -> { kiosk.unlock(this); kiosk.scheduleRelock(pausedUntil) }
                else -> {
                    if (pausedUntil != 0L) graph.kiosk.setPausedUntil(0)
                    if (kiosk.lock(this)) graph.kiosk.setApplied(true)
                }
            }
        }
    }

    /** Switches the home entry, reopening the wall if switching it off is about to close this home-task copy. */
    private fun setHomeEntry(on: Boolean) {
        val openedAsHome = componentName == HomeApp.component(this)
        val was = HomeApp.isEnabled(this)
        HomeApp.setEnabled(this, on)
        if (was && !on && openedAsHome) (application as ClockWallApp).reopenSoon()
    }

    private fun leaveKiosk(to: DisplayMode, removeOwner: Boolean = false) = lifecycleScope.launch {
        if (removeOwner) kiosk.removeDeviceOwner(this@MainActivity) else kiosk.release(this@MainActivity)
        graph.kiosk.setApplied(false)
        graph.kiosk.setPausedUntil(0)
        vm.updateSettings { it.copy(displayMode = to) }
        if (to == DisplayMode.HOME) { setHomeEntry(true); if (!HomeApp.isDefault(this@MainActivity)) HomeApp.openChooser(this@MainActivity) }
        else setHomeEntry(false)
    }

    private fun pauseKiosk() = lifecycleScope.launch {
        val until = System.currentTimeMillis() + Kiosk.PAUSE_MS
        graph.kiosk.setPausedUntil(until)
        kiosk.unlock(this@MainActivity)
        kiosk.scheduleRelock(until)
    }

    private fun becomeHome() {
        vm.updateSettings { it.copy(displayMode = DisplayMode.HOME) }
        HomeApp.setEnabled(this, true)
        if (!HomeApp.isDefault(this)) HomeApp.openChooser(this)
    }

    @Composable
    private fun App() {
        val state by vm.state.collectAsState()
        // Settings and the pages take the look picked in Settings → Clock & night; the wall keeps its own.
        val st = state
        val page = if (st == null) com.madroid.clockwall.ui.theme.Palettes.Dark else com.madroid.clockwall.ui.theme.pagePalette(
            st.settings.appearance, st.clock.parts(st.now).hour, st.settings.nightFrom, st.settings.nightTo,
            st.night,   // also while night is being previewed
            androidx.compose.foundation.isSystemInDarkTheme(),
        )
        com.madroid.clockwall.ui.theme.ProvidePageColors(page) { AppBody() }
    }

    @Composable
    private fun AppBody() {
        val state by vm.state.collectAsState()
        val syncing by vm.syncing.collectAsState()
        var screen by rememberSaveable { mutableStateOf(Screen.WALL) }
        var dialog by remember { mutableStateOf<KioskDialog?>(null) }
        val tick by resumed.collectAsState()
        val home by homePressed.collectAsState()
        val pinLength by graph.kiosk.pinLength.collectAsState(null)
        val paused by graph.kiosk.pausedUntil.collectAsState(0L)
        val system = remember(tick, pinLength, paused, state?.settings?.displayMode) {
            SystemStatus(kiosk.isDeviceOwner, HomeApp.isDefault(this), pinLength, paused)
        }
        LaunchedEffect(home) { if (home > 0) { screen = Screen.WALL; dialog = null } }
        val s = state ?: return Box(Modifier.fillMaxSize().background(Color(0xFF16222C)))
        val mode = s.settings.displayMode

        LaunchedEffect(s.settings.keepScreenOn) {
            if (s.settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val context = LocalContext.current
        val folder = s.settings.photoFolder
        val photos = remember(folder) { folder?.let { FolderPhotoSource(context.applicationContext, Uri.parse(it)) } }

        if (!s.settings.setupDone) {
            SetupScreen(
                SetupState(mode, s.status.hasCalendarUrl, s.settings.location, system),
                object : SetupCallbacks {
                    override fun setMode(mode: DisplayMode) { vm.updateSettings { it.copy(displayMode = mode) } }
                    override fun setCalendarUrl(url: String) { vm.setCalendarUrl(url) }
                    override fun setLocation(location: Location) { vm.updateSettings { it.copy(location = location) } }
                    override fun setPin(pin: String) { lifecycleScope.launch { graph.kiosk.setPin(pin) } }
                    override fun finish() {
                        vm.finishSetup()
                        if (mode == DisplayMode.HOME) becomeHome()
                    }
                },
            )
            return
        }
        // A home app, and kiosk above all, has nothing to go back to.
        BackHandler(screen != Screen.WALL || mode != DisplayMode.APP) {
            screen = when (screen) {
                Screen.LICENCES, Screen.SCAN, Screen.SCAN_PERSON -> Screen.SETTINGS
                else -> Screen.WALL
            }
        }
        Box(Modifier.fillMaxSize().cornerHold(mode == DisplayMode.KIOSK && screen == Screen.WALL && dialog == null) {
            dialog = KioskDialog.AskPin(AfterPin.EXIT_CHOICES)
        }) { Screens(s, syncing, photos, screen, system, onScreen = { screen = it }, onDialog = { dialog = it }) }
        when (val d = dialog) {
            null -> {}
            is KioskDialog.AskPin -> {
                val len = pinLength
                if (len == null) {
                    // No PIN was ever set (kiosk switched on by an older version): nothing to check.
                    LaunchedEffect(d) { dialog = afterPin(d.then) }
                } else {
                    PinPrompt(graph.kiosk, len, onOk = { dialog = afterPin(d.then) }, onCancel = { dialog = null },
                        title = if (d.then == AfterPin.CHANGE_PIN) "Enter the current PIN" else "Enter PIN to leave kiosk")
                }
            }
            is KioskDialog.PinThen -> {
                val len = pinLength
                if (len == null) LaunchedEffect(d) { dialog = null; d.run() }
                else PinPrompt(graph.kiosk, len, onOk = { dialog = null; d.run() }, onCancel = { dialog = null }, title = "Enter PIN to change medicines")
            }
            KioskDialog.ExitChoices -> KioskExitChoices(object : KioskExitActions {
                override fun pause() { dialog = null; pauseKiosk() }
                override fun switchToApp() { dialog = null; leaveKiosk(DisplayMode.APP) }
                override fun removeDeviceOwner() { dialog = null; leaveKiosk(DisplayMode.APP, removeOwner = true) }
                override fun cancel() { dialog = null }
            })
            is KioskDialog.NewPin -> PinChooserDialog(onChosen = { pin ->
                dialog = null
                lifecycleScope.launch {
                    graph.kiosk.setPin(pin)
                    if (d.thenKiosk) vm.updateSettings { it.copy(displayMode = DisplayMode.KIOSK) }
                }
            }, onCancel = { dialog = null })
        }
    }

    /** Runs [then] straight away, or after the PIN while in kiosk. */
    private fun guard(s: com.madroid.clockwall.ui.WallState, onDialog: (KioskDialog) -> Unit, then: () -> Unit) {
        if (s.settings.displayMode == DisplayMode.KIOSK) onDialog(KioskDialog.PinThen(then)) else then()
    }

    /** The next dialog once the PIN is right, or null when the action is done. */
    private fun afterPin(then: AfterPin): KioskDialog? = when (then) {
        AfterPin.EXIT_CHOICES -> KioskDialog.ExitChoices
        AfterPin.TO_APP -> { leaveKiosk(DisplayMode.APP); null }
        AfterPin.TO_HOME -> { leaveKiosk(DisplayMode.HOME); null }
        AfterPin.CHANGE_PIN -> KioskDialog.NewPin(thenKiosk = false)
    }

    @Composable
    private fun Screens(
        s: com.madroid.clockwall.ui.WallState,
        syncing: Boolean,
        photos: FolderPhotoSource?,
        screen: Screen,
        system: SystemStatus,
        onScreen: (Screen) -> Unit,
        onDialog: (KioskDialog) -> Unit,
    ) {
        val mode = s.settings.displayMode
        val timerState by graph.timer.state.collectAsState()
        val lastCustom by graph.timer.lastCustom.collectAsState()
        val timer = TimerUi(timerState, lastCustom, graph.timer, graph.timer.elapsed)
        // Time's up also shows over Settings and the other screens; on the wall, the wall shows it.
        if (screen != Screen.WALL) (timerState as? TimerState.Up)?.let { up ->
            Box(Modifier.fillMaxSize()) {
                OtherScreens(s, syncing, screen, system, mode, onScreen, onDialog)
                ProvideWallFor { TimerDone(timer, up) { t -> s.labels.time(t) } }
            }
            return
        }
        when (screen) {
            Screen.WALL -> WallScreen(s, photos, syncing, object : WallCallbacks {
                override fun openSettings() { onScreen(Screen.SETTINGS) }
                override fun syncNow() = vm.syncNow()
                override fun toggleTodo(key: String) { vm.toggleTodo(key) }
                override fun tickDose(key: String, mark: com.madroid.clockwall.health.Mark?) { vm.tickDose(key, mark) }
                override fun saveMedicine(m: com.madroid.clockwall.health.Medicine) { vm.saveMedicine(m) }
                override fun removeMedicine(id: String) { vm.removeMedicine(id) }
                override fun closeHealthAlert(snooze: Boolean) = vm.closeHealthAlert(snooze)
                override fun guardEdit(then: () -> Unit) = guard(s, onDialog, then)
                override fun setMeal(slot: com.madroid.clockwall.meals.Slot, meal: com.madroid.clockwall.meals.Meal?, date: kotlinx.datetime.LocalDate?, weekday: Int?) {
                    vm.setMeal(slot, meal, date, weekday)
                }
                override fun addMeals(entries: List<com.madroid.clockwall.meals.Entry>) { vm.addMeals(entries) }
                override fun saveDish(old: String?, dish: com.madroid.clockwall.meals.Dish) { vm.saveDish(old, dish) }
            }, timer = timer)
            else -> OtherScreens(s, syncing, screen, system, mode, onScreen, onDialog)
        }
    }

    /** The wall's sizing for the timer screens when they show over Settings. */
    @Composable
    private fun ProvideWallFor(content: @Composable () -> Unit) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            com.madroid.clockwall.ui.theme.ProvideWall(
                com.madroid.clockwall.ui.theme.Wall(maxWidth.value, maxHeight.value, androidx.compose.ui.platform.LocalDensity.current, com.madroid.clockwall.ui.theme.LocalPageColors.current), content,
            )
        }
    }

    @Composable
    private fun OtherScreens(
        s: com.madroid.clockwall.ui.WallState,
        syncing: Boolean,
        screen: Screen,
        system: SystemStatus,
        mode: DisplayMode,
        onScreen: (Screen) -> Unit,
        onDialog: (KioskDialog) -> Unit,
    ) {
        var draft by remember { mutableStateOf<PersonDraft?>(null) }
        // Coming back from a scan opens Settings on Calendar, where it started.
        var section by remember { mutableStateOf(com.madroid.clockwall.ui.settings.Section.MODE) }
        when (screen) {
            Screen.WALL -> {}
            Screen.SETTINGS -> SettingsScreen(s, syncing, system = system, initial = section, cb = object : SettingsCallbacks {
                override fun back() { section = com.madroid.clockwall.ui.settings.Section.MODE; onScreen(Screen.WALL) }
                override fun update(change: (WallSettings) -> WallSettings) { vm.updateSettings(change) }
                override fun setCalendarUrl(url: String?) { vm.setCalendarUrl(url) }
                override fun syncNow() = vm.syncNow()
                override fun previewNight() { vm.previewNight(); onScreen(Screen.WALL) }
                override fun pickPhotoFolder() = pickFolder.launch(null)
                override fun openLicenses() { onScreen(Screen.LICENCES) }
                override fun scanQr() { section = com.madroid.clockwall.ui.settings.Section.CALENDAR; onScreen(Screen.SCAN) }
                override fun scanPersonQr(id: String?, name: String, color: Int) {
                    draft = PersonDraft(id, name, color); section = com.madroid.clockwall.ui.settings.Section.CALENDAR; onScreen(Screen.SCAN_PERSON)
                }
                override fun savePerson(id: String?, name: String, color: Int, url: String?) { vm.savePerson(id, name, color, url) }
                override fun removePerson(id: String) { vm.removePerson(id) }
                override fun saveMedicine(m: com.madroid.clockwall.health.Medicine) { vm.saveMedicine(m) }
                override fun removeMedicine(id: String) { vm.removeMedicine(id) }
                override fun saveDish(old: String?, dish: com.madroid.clockwall.meals.Dish) { vm.saveDish(old, dish) }
                override fun guardEdit(then: () -> Unit) = guard(s, onDialog, then)
                override fun chooseMode(to: DisplayMode) {
                    when {
                        mode == DisplayMode.KIOSK -> onDialog(KioskDialog.AskPin(if (to == DisplayMode.HOME) AfterPin.TO_HOME else AfterPin.TO_APP))
                        to == DisplayMode.HOME -> becomeHome()
                        to == DisplayMode.KIOSK && system.pinLength == null -> onDialog(KioskDialog.NewPin(thenKiosk = true))
                        else -> vm.updateSettings { it.copy(displayMode = to) }
                    }
                }
                override fun openHomeSettings() = HomeApp.openChooser(this@MainActivity)
                override fun openScreenSaverSettings() = HomeApp.openScreenSaverSettings(this@MainActivity)
                override fun leaveKiosk() = onDialog(KioskDialog.AskPin(AfterPin.EXIT_CHOICES))
                override fun changePin() = onDialog(KioskDialog.AskPin(AfterPin.CHANGE_PIN))
                override fun lockNow() {
                    lifecycleScope.launch { kiosk.cancelRelock(); graph.kiosk.setPausedUntil(0) }
                    onScreen(Screen.WALL)
                }
            })
            Screen.SCAN -> ScanScreen(onPayload = { vm.applySetup(it) }, onBack = { onScreen(Screen.SETTINGS) })
            Screen.SCAN_PERSON -> {
                val d = draft
                if (d == null) LaunchedEffect(Unit) { onScreen(Screen.SETTINGS) }
                else com.madroid.clockwall.ui.setup.PersonScanScreen(d.name, onLink = { vm.savePerson(d.id, d.name, d.color, it) }, onBack = { onScreen(Screen.SETTINGS) })
            }
            Screen.LICENCES -> Licences { onScreen(Screen.SETTINGS) }
        }
    }

    @Composable
    private fun Licences(onBack: () -> Unit) {
        val text = remember { runCatching { assets.open("licenses/inter-OFL.txt").bufferedReader().readText() }.getOrDefault("") }
        val pal = com.madroid.clockwall.ui.theme.LocalWall.current.colors
        Column(Modifier.fillMaxSize().background(pal.bg).verticalScroll(rememberScrollState()).padding(40.dp)) {
            BasicText("Back", Modifier.tap(onBack).padding(bottom = 24.dp), TextStyle(color = pal.accent, fontSize = 20.sp))
            BasicText("The Inter typeface, bundled with ClockWall", Modifier.padding(bottom = 16.dp), TextStyle(color = Color.White, fontSize = 22.sp))
            BasicText(text, style = TextStyle(color = pal.navText, fontSize = 14.sp, fontFamily = FontFamily.Monospace))
        }
    }
}
