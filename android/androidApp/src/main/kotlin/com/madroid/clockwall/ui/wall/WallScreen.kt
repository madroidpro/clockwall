package com.madroid.clockwall.ui.wall

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import com.madroid.clockwall.data.SceneMode
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.photos.PhotoSource
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.overlays.Overlay
import com.madroid.clockwall.ui.overlays.TodoOverlay
import com.madroid.clockwall.ui.overlays.WeatherOverlay
import com.madroid.clockwall.ui.overlays.WeekOverlay
import com.madroid.clockwall.ui.scenes.SceneCanvas
import com.madroid.clockwall.ui.scenes.Scenes
import com.madroid.clockwall.ui.theme.ProvideWall
import com.madroid.clockwall.ui.theme.Wall
import com.madroid.clockwall.ui.theme.WallColors
import com.madroid.clockwall.ui.theme.text
import com.madroid.clockwall.tools.TimerState
import com.madroid.clockwall.ui.tools.TimerButton
import com.madroid.clockwall.ui.tools.TimerChip
import com.madroid.clockwall.ui.tools.TimerDone
import com.madroid.clockwall.ui.tools.TimerFull
import com.madroid.clockwall.ui.tools.TimerPicker
import com.madroid.clockwall.ui.tools.TimerUi
import com.madroid.clockwall.ui.tools.timerSpot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import kotlinx.coroutines.delay

/** The timer screens opened from the wall. */
enum class TimerPanel { PICKER, FULL }

/** What the wall can ask of the app. */
interface WallCallbacks {
    fun openSettings()
    fun syncNow()
    fun toggleTodo(key: String)
    // Healthcare (Android only)
    fun tickDose(key: String, mark: com.madroid.clockwall.health.Mark?) {}
    fun saveMedicine(m: com.madroid.clockwall.health.Medicine) {}
    fun removeMedicine(id: String) {}
    /** Closes the dose reminder; with [snooze] it comes back in 10 minutes. */
    fun closeHealthAlert(snooze: Boolean) {}
    /** Runs [then] once changing medicines is allowed: at once, or after the PIN in kiosk. */
    fun guardEdit(then: () -> Unit) { then() }
    // Meal plan (Android only)
    fun setMeal(slot: com.madroid.clockwall.meals.Slot, meal: com.madroid.clockwall.meals.Meal?, date: kotlinx.datetime.LocalDate?, weekday: Int?) {}
    fun addMeals(entries: List<com.madroid.clockwall.meals.Entry>) {}
    fun saveDish(old: String?, dish: com.madroid.clockwall.meals.Dish) {}
}

/**
 * The whole wall: background, scrim, the chosen layout, and the overlays.
 * [overlay] is hoisted so tests can show an overlay directly.
 */
/** How far across the screen a swipe has to go to open the calendar. */
private const val SWIPE_FRACTION = 0.15f

@Composable
fun WallScreen(
    s: WallState,
    photos: PhotoSource?,
    syncing: Boolean,
    callbacks: WallCallbacks,
    initialOverlay: Overlay? = null,
    showBackground: Boolean = true,
    timer: TimerUi? = null,
    initialTimerPanel: TimerPanel? = null,
) {
    var overlay by remember { mutableStateOf(initialOverlay) }
    var timerPanel by remember { mutableStateOf(initialTimerPanel) }
    var tapBar by remember { mutableIntStateOf(0) }
    val actions = remember {
        object : WallActions {
            override fun openWeek() { overlay = Overlay.WEEK }
            override fun openTodo() { overlay = Overlay.TODO }
            override fun openWeather() { overlay = Overlay.WEATHER }
            override fun openMeals() { overlay = Overlay.MEALS }
        }
    }
    val health = remember(callbacks) {
        object : com.madroid.clockwall.ui.health.HealthActions {
            override fun tick(key: String, mark: com.madroid.clockwall.health.Mark?) = callbacks.tickDose(key, mark)
            override fun save(m: com.madroid.clockwall.health.Medicine) = callbacks.saveMedicine(m)
            override fun remove(id: String) = callbacks.removeMedicine(id)
            override fun guardEdit(then: () -> Unit) = callbacks.guardEdit(then)
        }
    }
    val kioskFree = s.settings.mealsKioskEdit
    val meals = remember(callbacks, kioskFree) {
        object : com.madroid.clockwall.ui.meals.MealActions {
            override fun set(slot: com.madroid.clockwall.meals.Slot, meal: com.madroid.clockwall.meals.Meal?, date: kotlinx.datetime.LocalDate?, weekday: Int?) =
                callbacks.setMeal(slot, meal, date, weekday)
            override fun addAll(entries: List<com.madroid.clockwall.meals.Entry>) = callbacks.addMeals(entries)
            override fun saveDish(old: String?, dish: com.madroid.clockwall.meals.Dish) = callbacks.saveDish(old, dish)
            override fun guardEdit(then: () -> Unit) = if (kioskFree) then() else callbacks.guardEdit(then)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(if (s.night) WallColors.night else WallColors.background)) {
        val wall = Wall(maxWidth.value, maxHeight.value, LocalDensity.current)
        ProvideWall(wall) {
            val bgAlpha by animateFloatAsState(if (s.night) 0f else 1f, tween(4000), label = "bg")
            if (showBackground) Box(Modifier.fillMaxSize().alpha(bgAlpha)) { Background(s, photos) }
            if (!s.night) Scrim(s.layout)
            val uiAlpha by animateFloatAsState(if (s.night) 0.45f else 1f, tween(4000), label = "ui")
            // Android only: a swipe from left to right opens this month's calendar (Settings → Calendar turns it off).
            // It starts after the touch slop, so taps on the panels still work.
            val swipe = if (!s.settings.swipeCalendar) Modifier else Modifier.pointerInput(Unit) {
                var dx = 0f
                var dy = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDrag = { change, drag -> dx += drag.x; dy += drag.y; change.consume() },
                    onDragEnd = {
                        if (dx > size.width * SWIPE_FRACTION && dx > 2 * kotlin.math.abs(dy) && overlay == null && timerPanel == null) overlay = Overlay.MONTH
                    },
                )
            }
            Box(Modifier.fillMaxSize().alpha(uiAlpha).then(swipe).tap { tapBar++ }.testTag(Tags.WALL)) {
                when (s.layout) {
                    Layout.A -> LayoutA(s, actions)
                    Layout.B -> LayoutB(s, actions)
                    Layout.C -> LayoutC(s, actions)
                    Layout.D -> LayoutD(s, actions)
                    Layout.E -> LayoutE(s, actions)
                    Layout.F -> LayoutF(s, actions)
                    Layout.G -> LayoutG(s, actions)
                    Layout.H -> LayoutH(s, actions)
                }
                s.batteryBadge?.let { b ->
                    val m = if (s.layout.isBig) Modifier.align(Alignment.TopCenter).padding(top = wall.vw(1.5f))
                    else Modifier.align(Alignment.TopEnd).padding(top = wall.vw(1.5f), end = wall.vw(if (s.layout == Layout.C) 2.4f else 2.4f))
                    BatteryBadge(b, m)
                }
            }
            // A tap anywhere shows the Settings button for 5 seconds, as the web version's tap bar.
            var barVisible by remember { mutableStateOf(false) }
            LaunchedEffect(tapBar) {
                if (tapBar > 0) { barVisible = true; delay(5_000); barVisible = false }
            }
            // While a timer runs, its chip sits in the spot kept free for it on this layout.
            val active = timer?.state as? TimerState.Active
            if (timer != null && active != null) {
                val (x, y) = timerSpot(s.layout)
                TimerChip(timer, active.countdown, { s.labels.time(it) }, s.night, onOpen = { timerPanel = TimerPanel.FULL },
                    modifier = Modifier.offset(maxWidth * x, maxHeight * y))
            } else if (s.settings.healthOnWall && com.madroid.clockwall.ui.health.chipText(s) != null) {
                // Healthcare's next or due dose uses the same free spot; a running timer has it first.
                val (x, y) = timerSpot(s.layout)
                com.madroid.clockwall.ui.health.HealthChip(s, onOpen = { overlay = Overlay.HEALTH }, modifier = Modifier.offset(maxWidth * x, maxHeight * y))
            } else if (s.layout != Layout.A) {
                // The next meal too, last in line (layout A has it in the event strip instead).
                val (x, y) = timerSpot(s.layout)
                com.madroid.clockwall.ui.meals.MealChip(s, onOpen = { overlay = Overlay.MEALS }, modifier = Modifier.offset(maxWidth * x, maxHeight * y))
            }
            AnimatedVisibility(barVisible, Modifier.align(Alignment.TopEnd), enter = fadeIn(), exit = fadeOut()) {
                Row(
                    Modifier.padding(top = wall.vw(if (s.batteryBadge != null && !s.layout.isBig) 4.6f else 1.5f), end = wall.vw(2.4f)),
                    horizontalArrangement = Arrangement.spacedBy(wall.vw(0.8f)),
                ) {
                    com.madroid.clockwall.ui.meals.MealButton { barVisible = false; overlay = Overlay.MEALS }
                    com.madroid.clockwall.ui.health.HealthButton { barVisible = false; overlay = Overlay.HEALTH }
                    if (timer != null) TimerButton {
                        barVisible = false
                        timerPanel = if (timer.state is TimerState.Active) TimerPanel.FULL else TimerPanel.PICKER
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(wall.vw(0.6f))).background(Color(0xE62A3D4B))
                            .tap { barVisible = false; callbacks.openSettings() }
                            .padding(horizontal = wall.vw(1.6f), vertical = wall.vw(0.8f)),
                    ) { Line("Settings", wall.text(1.3f, weight = FontWeight.Medium)) }
                }
            }
            // Everything over the wall takes the pages' look (light or dark); the wall itself stays dark glass.
            com.madroid.clockwall.ui.theme.PageColors {
            when (overlay) {
                Overlay.WEEK -> WeekOverlay(s, syncing, callbacks::syncNow, onClose = { overlay = null })
                Overlay.MONTH -> WeekOverlay(s, syncing, callbacks::syncNow, onClose = { overlay = null }, startInMonth = true)
                Overlay.TODO -> TodoOverlay(s, callbacks::toggleTodo) { overlay = null }
                Overlay.WEATHER -> WeatherOverlay(s) { overlay = null }
                Overlay.HEALTH -> com.madroid.clockwall.ui.health.HealthPage(s, health) { overlay = null }
                Overlay.MEALS -> com.madroid.clockwall.ui.meals.MealPage(s, meals) { overlay = null }
                null -> Unit
            }
            // At dose time: the reminder card, over everything but the Healthcare page itself.
            if (s.health.alert && overlay != Overlay.HEALTH) {
                com.madroid.clockwall.ui.health.HealthReminder(s, health, onClose = callbacks::closeHealthAlert, onOpenPage = { overlay = Overlay.HEALTH })
            }
            if (timer != null) {
                // The full view closes when the timer goes off or is cancelled elsewhere.
                LaunchedEffect(timerPanel, active == null) { if (timerPanel == TimerPanel.FULL && active == null) timerPanel = null }
                when (timerPanel) {
                    TimerPanel.PICKER -> TimerPicker(
                        timer.lastCustomMs,
                        onPreset = { timer.actions.start(it); timerPanel = null },
                        onCustom = { timer.actions.startCustom(it); timerPanel = null },
                        onClose = { timerPanel = null },
                    )
                    TimerPanel.FULL -> if (active != null) TimerFull(timer, active.countdown, { s.labels.time(it) }) { timerPanel = null }
                    null -> Unit
                }
                // Time's up shows over everything on the wall, overlays included.
                (timer.state as? TimerState.Up)?.let { TimerDone(timer, it) { t -> s.labels.time(t) } }
            }
            }
        }
    }
}

/** The soft shade behind the clock and events, as #scrim in the web version. */
@Composable
private fun Scrim(layout: Layout) {
    val dark = Color(0xFF0A1218)
    val darkBig = Color(0xFF080E13)
    Box(Modifier.fillMaxSize()) {
        when (layout) {
            Layout.A, Layout.B -> Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.65f)
                .background(Brush.verticalGradient(listOf(dark.copy(alpha = 0f), dark.copy(alpha = 0.7f)))))
            Layout.C -> Box(Modifier.align(Alignment.TopStart).fillMaxWidth().fillMaxHeight(0.55f)
                .background(Brush.verticalGradient(listOf(dark.copy(alpha = 0.6f), dark.copy(alpha = 0f)))))
            Layout.D -> Unit
            Layout.E -> Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.72f)
                .background(Brush.verticalGradient(listOf(darkBig.copy(alpha = 0f), darkBig.copy(alpha = 0.86f)))))
            Layout.F -> Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.56f).fillMaxHeight(0.70f)
                .background(Brush.verticalGradient(listOf(darkBig.copy(alpha = 0f), darkBig.copy(alpha = 0.82f)))))
            Layout.G, Layout.H -> {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to darkBig.copy(alpha = 0.72f), 0.62f to darkBig.copy(alpha = 0f))))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.52f to darkBig.copy(alpha = 0f), 1f to darkBig.copy(alpha = 0.7f))))
            }
        }
    }
}

/**
 * Photos from the picked folder when there are any, otherwise the built-in scenes.
 * Follow the sun keeps one scene and redraws it every 5 minutes; otherwise the picture changes every interval.
 */
@Composable
private fun Background(s: WallState, photos: PhotoSource?) {
    var list by remember(photos) { mutableStateOf<List<Uri>?>(null) }
    var photo by remember(photos) { mutableStateOf<ImageBitmap?>(null) }
    var sceneStep by remember { mutableIntStateOf(0) }
    val interval = s.settings.intervalMs
    val wall = com.madroid.clockwall.ui.theme.LocalWall.current
    val density = LocalDensity.current

    LaunchedEffect(photos, interval) {
        if (photos == null) { list = emptyList(); return@LaunchedEffect }
        var order = emptyList<Uri>()
        var i = 0
        while (true) {
            if (i >= order.size) { order = photos.list().shuffled(); i = 0; list = order }   // new files are picked up each round
            if (order.isEmpty()) { photo = null; delay(60_000); continue }
            val (w, h) = with(density) { wall.vw(100f).roundToPx() to (wall.heightDp * density.density).toInt() }
            photos.load(order[i++], w, h)?.let { photo = it }
            delay(interval)
        }
    }
    val usingScenes = list != null && (list!!.isEmpty() || photo == null)
    val followSun = s.settings.sceneMode == SceneMode.SUN
    LaunchedEffect(usingScenes, followSun, interval) {
        if (usingScenes && !followSun) while (true) { delay(interval); sceneStep++ }
    }

    if (!usingScenes) {
        Crossfade(photo, animationSpec = tween(2000), label = "photo") { img ->
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        return
    }
    // Light and scene choice change only every 5 minutes, as refreshScene in the web version.
    val bucket = s.now / (5 * 60_000)
    val sceneId = if (followSun) {
        Scenes.chosen(s.settings.scenePick, s.today).let { if (Scenes.allowed(it, s.light)) it else 0 }
    } else {
        val order = listOf(0, 1, 2, 3, 4, 5).filter { Scenes.allowed(it, s.light) }
        order[sceneStep % order.size]
    }
    val art = remember(sceneId, bucket, s.layout) { Scenes.art(sceneId, s.light, s.moonPhase) }
    Crossfade(art, animationSpec = tween(2000), label = "scene") { SceneCanvas(it, Modifier.fillMaxSize()) }
}
