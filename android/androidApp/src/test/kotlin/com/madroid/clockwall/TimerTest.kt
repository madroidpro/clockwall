package com.madroid.clockwall

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.tools.ChimeSound
import com.madroid.clockwall.tools.Chime
import com.madroid.clockwall.tools.Countdown
import com.madroid.clockwall.tools.Countdown.Companion.MINUTE
import com.madroid.clockwall.tools.SavedTimer
import com.madroid.clockwall.tools.TimerActions
import com.madroid.clockwall.tools.TimerController
import com.madroid.clockwall.tools.TimerMemory
import com.madroid.clockwall.tools.TimerState
import com.madroid.clockwall.ui.tools.TimerTags
import com.madroid.clockwall.ui.tools.TimerUi
import com.madroid.clockwall.ui.wall.TimerPanel
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

private class FakeChime : Chime {
    var plays = 0
    var stops = 0
    override fun play() { plays++ }
    override fun stop() { stops++ }
}

private class FakeMemory(var saved: SavedTimer? = null) : TimerMemory {
    override suspend fun load() = saved
    override suspend fun save(t: SavedTimer) { saved = t }
}

class TimerControllerTest {
    private fun TestScope.controller(memory: FakeMemory = FakeMemory(), chime: Chime = FakeChime(), boot: Int = 1): Pair<TimerController, CoroutineScope> {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val c = TimerController(scope, memory, chime, elapsed = { testScheduler.currentTime }, boot = { boot })
        runCurrent()
        return c to scope
    }

    @Test fun goesOffThenChimesForAMinuteAndStaysUntilDismissed() = runTest {
        val chime = FakeChime()
        val (t, scope) = controller(chime = chime)
        t.start(5 * MINUTE)
        advanceTimeBy(5 * MINUTE - 1); runCurrent()
        assertTrue(t.state.value is TimerState.Active)
        assertEquals(0, chime.plays)
        advanceTimeBy(1); runCurrent()
        assertTrue(t.state.value is TimerState.Up)
        advanceTimeBy(10 * MINUTE); runCurrent()
        assertEquals("a chime every 2 seconds for a minute", 30, chime.plays)
        assertTrue("still on screen until dismissed", t.state.value is TimerState.Up)
        t.dismiss(); runCurrent()
        assertEquals(TimerState.Idle, t.state.value)
        scope.cancel()
    }

    @Test fun dismissStopsTheChimeAtOnce() = runTest {
        val chime = FakeChime()
        val (t, scope) = controller(chime = chime)
        t.start(MINUTE)
        advanceTimeBy(MINUTE + 5_000); runCurrent()
        val played = chime.plays
        t.dismiss(); runCurrent()
        advanceTimeBy(MINUTE); runCurrent()
        assertEquals(played, chime.plays)
        assertTrue(chime.stops > 0)
        scope.cancel()
    }

    @Test fun pausedNeverGoesOffAndPlusMinuteAddsTime() = runTest {
        val (t, scope) = controller()
        t.start(MINUTE)
        advanceTimeBy(30_000); runCurrent()
        t.pause(); runCurrent()
        advanceTimeBy(10 * MINUTE); runCurrent()
        val paused = (t.state.value as TimerState.Active).countdown
        assertEquals(30_000, paused.left(testScheduler.currentTime))
        t.resume(); t.plusMinute(); runCurrent()
        advanceTimeBy(89_999); runCurrent()
        assertTrue(t.state.value is TimerState.Active)
        advanceTimeBy(1); runCurrent()
        assertTrue(t.state.value is TimerState.Up)
        // +1 min on the Time's up screen starts a fresh minute.
        t.plusMinute(); runCurrent()
        assertEquals(MINUTE, (t.state.value as TimerState.Active).countdown.left(testScheduler.currentTime))
        scope.cancel()
    }

    @Test fun carriesOnAfterTheAppRestartsButNotAfterAReboot() = runTest {
        val memory = FakeMemory()
        val (first, s1) = controller(memory)
        first.startCustom(3 * MINUTE)
        runCurrent()
        s1.cancel()
        advanceTimeBy(MINUTE)

        val (again, s2) = controller(memory)
        assertEquals(2 * MINUTE, (again.state.value as TimerState.Active).countdown.left(testScheduler.currentTime))
        assertEquals("the custom time is remembered", 3 * MINUTE, again.lastCustom.value)
        s2.cancel()

        // Went off while the app was closed: it shows Time's up.
        advanceTimeBy(5 * MINUTE)
        val (late, s3) = controller(memory)
        assertTrue(late.state.value is TimerState.Up)
        s3.cancel()

        val (rebooted, s4) = controller(memory, boot = 2)
        assertEquals(TimerState.Idle, rebooted.state.value)
        assertEquals(3 * MINUTE, rebooted.lastCustom.value)
        s4.cancel()
    }
}

class ChimeSoundTest {
    @Test fun aSoftChimeThatStartsAndEndsInSilence() {
        val pcm = ChimeSound.pcm()
        assertEquals((1.6 * ChimeSound.RATE).toInt(), pcm.size)
        val peak = pcm.maxOf { abs(it.toInt()) }
        assertTrue("loud enough to hear: $peak", peak > Short.MAX_VALUE / 4)
        assertTrue("never clips: $peak", peak < Short.MAX_VALUE * 0.9)
        assertTrue("starts quietly", abs(pcm[0].toInt()) < 100)
        assertTrue("ends quietly, no click", abs(pcm.last().toInt()) < 100)
    }
}

/** Records what the timer screens ask for. */
private class RecordingActions : TimerActions {
    val calls = mutableListOf<String>()
    override fun start(durationMs: Long) { calls += "start ${durationMs / 1000}" }
    override fun startCustom(durationMs: Long) { calls += "custom ${durationMs / 1000}" }
    override fun pause() { calls += "pause" }
    override fun resume() { calls += "resume" }
    override fun plusMinute() { calls += "plus" }
    override fun cancel() { calls += "cancel" }
    override fun dismiss() { calls += "dismiss" }
}

private val noCallbacks = object : WallCallbacks {
    override fun openSettings() {}
    override fun syncNow() {}
    override fun toggleTodo(key: String) {}
}

/** The timer's clock in these tests: 1000 s after boot. */
private const val NOW = 1_000_000L

private fun running(leftMs: Long, totalMs: Long = 5 * MINUTE, paused: Boolean = false) =
    TimerState.Active(if (paused) Countdown(totalMs, pausedLeft = leftMs) else Countdown(totalMs, endsAt = NOW + leftMs))

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class TimerBehaviourTest {
    @get:Rule val compose = createComposeRule()
    private val actions = RecordingActions()

    private fun show(state: TimerState, layout: Layout = Layout.A): (TimerState) -> Unit {
        var st by mutableStateOf(state)
        val wall = Demo.state(Demo.at(12, 30), layout)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            WallScreen(wall, null, false, noCallbacks, showBackground = false,
                timer = TimerUi(st, SavedTimer.DEFAULT_CUSTOM_MS, actions, elapsed = { NOW }, wallNow = { Demo.at(12, 30) }))
        }
        compose.mainClock.advanceTimeBy(500)
        return { st = it; compose.mainClock.advanceTimeBy(500) }
    }

    /** A tap, then time for it to land (the test clock only moves when told to). */
    private fun press(node: androidx.compose.ui.test.SemanticsNodeInteraction) {
        node.performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
    }

    /** A tap on an empty bit of the wall, which brings up Timer and Settings. */
    private fun tapTheSky() {
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.6f, height * 0.33f)) }
        compose.waitForIdle()
        repeat(5) { compose.mainClock.advanceTimeBy(100) }
    }

    @Test fun aTapShowsTimerBesideSettingsAndAPresetStartsAtOnce() {
        show(TimerState.Idle)
        tapTheSky()
        compose.mainClock.advanceTimeBy(500)
        press(compose.onNodeWithText("Timer"))
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Quick start: tap to begin").assertIsDisplayed()
        press(compose.onNodeWithText("10"))
        compose.mainClock.advanceTimeBy(500)
        assertEquals(listOf("start 600"), actions.calls)
    }

    @Test fun theStepperSetsYourOwnTime() {
        show(TimerState.Idle, Layout.E)
        tapTheSky()
        compose.mainClock.advanceTimeBy(500)
        press(compose.onNodeWithText("Timer"))
        compose.mainClock.advanceTimeBy(500)
        press(compose.onNodeWithTag("min-more"))
        press(compose.onNodeWithTag("sec-less"))
        compose.mainClock.advanceTimeBy(100)
        press(compose.onNodeWithText("Start 13:25"))
        compose.mainClock.advanceTimeBy(500)
        assertEquals(listOf("custom ${13 * 60 + 25}"), actions.calls)
    }

    @Test fun theChipOpensTheFullViewWithItsButtons() {
        show(running(3 * MINUTE + 54_000))
        compose.onNodeWithText("3:54").assertIsDisplayed()
        compose.onNodeWithText("ends 12:33 pm").assertIsDisplayed()
        press(compose.onNodeWithTag(TimerTags.CHIP))
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Ends at 12:33 pm").assertIsDisplayed()
        press(compose.onNodeWithText("Pause"))
        press(compose.onNodeWithText("+1 min"))
        press(compose.onNodeWithText("Cancel"))
        assertEquals(listOf("pause", "plus", "cancel"), actions.calls)
    }

    @Test fun timesUpShowsOverAnOpenOverlayAndATapDismisses() {
        val set = show(running(3 * MINUTE))
        set(TimerState.Up(5 * MINUTE, since = NOW - 5_000))
        compose.onNodeWithText("Time's up").assertIsDisplayed()
        compose.onNodeWithText("Chiming · stops by itself after 1 minute. A tap anywhere also dismisses.").assertIsDisplayed()
        press(compose.onNodeWithText("Dismiss"))
        assertEquals(listOf("dismiss"), actions.calls)
        set(TimerState.Up(5 * MINUTE, since = NOW - 2 * MINUTE))
        compose.onNodeWithText("Went off at 12:28 pm. Tap anywhere to dismiss.").assertIsDisplayed()
    }
}

/** The timer on every layout, and its screens. Images go to androidApp/build/outputs/roborazzi/<ratio>/timer-*.png. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class TimerScreens(private val ratio: String) {
    @get:Rule val compose = createComposeRule()

    private fun shoot(name: String, state: TimerState, layout: Layout = Layout.A, hour: Int = 12, panel: TimerPanel? = null) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            WallScreen(Demo.state(Demo.at(hour, 30), layout), null, false, noCallbacks, initialTimerPanel = panel,
                timer = TimerUi(state, SavedTimer.DEFAULT_CUSTOM_MS, RecordingActions(), elapsed = { NOW }, wallNow = { Demo.at(hour, 30) }))
        }
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$ratio/timer-$name.png")
    }

    private val run = running(3 * MINUTE + 54_000)

    @Test fun onA() = shoot("A", run, Layout.A)
    @Test fun onB() = shoot("B", run, Layout.B)
    @Test fun onC() = shoot("C", run, Layout.C)
    @Test fun onD() = shoot("D", run, Layout.D)
    @Test fun onE() = shoot("E", run, Layout.E)
    @Test fun onF() = shoot("F", run, Layout.F)
    @Test fun onG() = shoot("G", run, Layout.G)
    @Test fun onH() = shoot("H", run, Layout.H)
    @Test fun atNight() = shoot("night", run, Layout.A, hour = 23)
    @Test fun lastSeconds() = shoot("last-seconds", running(7_000), Layout.E)
    @Test fun picker() = shoot("picker", TimerState.Idle, panel = TimerPanel.PICKER)
    @Test fun full() = shoot("full", run, panel = TimerPanel.FULL)
    @Test fun fullPaused() = shoot("full-paused", running(3 * MINUTE + 54_000, paused = true), panel = TimerPanel.FULL)
    @Test fun up() = shoot("up", TimerState.Up(5 * MINUTE, since = NOW - 1_000))
}

@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
class Timer16x10 : TimerScreens("16x10")

@Config(sdk = [35], qualifiers = "w1366dp-h768dp-land-mdpi")
class Timer16x9 : TimerScreens("16x9")
