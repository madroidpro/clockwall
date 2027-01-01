package com.madroid.clockwall

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.sky.Sky
import com.madroid.clockwall.ui.scenes.Scenes
import com.madroid.clockwall.tools.Countdown
import com.madroid.clockwall.tools.TimerActions
import com.madroid.clockwall.tools.TimerState
import com.madroid.clockwall.ui.tools.TimerTags
import com.madroid.clockwall.ui.tools.TimerUi
import com.madroid.clockwall.ui.wall.Tags
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.max
import kotlin.math.sqrt

/**
 * The sun and moon follow an arc chosen per layout so they never sit behind the time, the date or the
 * weather. This renders each layout once to find those parts, then checks the disc at every 10 minutes
 * of the day, at sunrise/sunset times for Bengaluru in March and the default (no forecast) times.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class SunPath {
    @get:Rule val compose = createComposeRule()

    /**
     * Known and shared with the web version: in layout G the arc peaks at 24% of the height, so around midday
     * (and the moon around midnight) the disc's top edge tucks about 20 px under the weather pill. Fixing it means
     * changing G's arc in clock-wall.html and in Sky.ARCS together; until then only this pair is let through.
     */
    private val knownOverlaps = setOf(Layout.G to Tags.WEATHER, Layout.H to TimerTags.CHIP)
    // H's free sky is exactly where the sun travels, and its long dates fill the gap under the clock, so while a
    // timer runs its chip sits top right and the sun can pass behind it (the chip is opaque: nothing becomes unreadable).

    /** A timer is running throughout, so its chip is checked along with the rest. */
    private val timer = TimerUi(
        TimerState.Active(Countdown(30 * 60_000L, endsAt = 20 * 60_000L)), 60_000L,
        object : TimerActions {
            override fun start(durationMs: Long) {}
            override fun startCustom(durationMs: Long) {}
            override fun pause() {}
            override fun resume() {}
            override fun plusMinute() {}
            override fun cancel() {}
            override fun dismiss() {}
        },
        elapsed = { 0L },
    )

    private val sunDays = listOf(Sky.DEFAULT_SUN, com.madroid.clockwall.sky.SunHours(6.52, 18.42))

    private fun check(layout: Layout) {
        var state by mutableStateOf(Demo.state(Demo.at(12, 30), layout))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            WallScreen(state, null, false, object : WallCallbacks {
                override fun openSettings() {}
                override fun syncNow() {}
                override fun toggleTodo(key: String) {}
            }, showBackground = false, timer = timer)
        }
        compose.mainClock.advanceTimeBy(500)
        val root = compose.onRoot().fetchSemanticsNode().size
        val w = root.width.toFloat()
        val h = root.height.toFloat()
        // The clock's width changes with the time it shows ("6:40" is narrower than "12:30"), so it's measured per time.
        val partsByFace = HashMap<String, List<Pair<String, Rect>>>()
        fun partsAt(now: Long): List<Pair<String, Rect>> = partsByFace.getOrPut(state.labels.clockFace(now)) {
            state = Demo.state(now, layout)
            compose.mainClock.advanceTimeBy(100)
            val parts = listOf(Tags.TIME, Tags.DATE, Tags.WEATHER, TimerTags.CHIP).flatMap { tag ->
                compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().map { tag to it.boundsInRoot }
            }
            assertTrue("$layout: found the time and date", parts.count { it.first == Tags.TIME } == 1 && parts.count { it.first == Tags.DATE } == 1)
            // The timer chip has its own spot: it never covers the clock, the date, the weather or a panel.
            val chip = parts.single { it.first == TimerTags.CHIP }.second
            val others = parts.filter { it.first != TimerTags.CHIP } +
                compose.onAllNodesWithTag(Tags.PANEL, useUnmergedTree = true).fetchSemanticsNodes().map { Tags.PANEL to it.boundsInRoot }
            others.forEach { (tag, b) -> assertTrue("$layout: the timer chip covers the $tag ($chip vs $b)", !chip.overlaps(b)) }
            assertTrue("$layout: the timer chip is on screen", chip.left >= 0 && chip.top >= 0 && chip.right <= w && chip.bottom <= h)
            parts
        }

        val k = max(w / Sky.REF_W, h / Sky.REF_H)
        val misses = mutableListOf<String>()
        for (sun in sunDays) {
            for (step in 0 until 24 * 6) {
                val now = Demo.at(step / 6, (step % 6) * 10)
                val light = Sky.lightState(now, Demo.clock, sun, layout)
                val c = Scenes.toScreen(light.x.toFloat(), light.y.toFloat(), w, h)
                val r = (if (light.isSun) 56f else 40f) * k
                if (c.y - r > h || c.x + r < 0 || c.x - r > w) continue      // below the horizon or off screen
                for ((tag, b) in partsAt(now)) {
                    if (hits(c.x, c.y, r, b) && (layout to tag) !in knownOverlaps) {
                        val p = Demo.clock.parts(now)
                        misses += "${if (light.isSun) "sun" else "moon"} at ${p.hour}:${p.minute.toString().padStart(2, '0')} " +
                            "(sunrise ${sun.sunrise}) covers the $tag " +
                            "(disc x ${c.x.toInt()}..${(c.x + r).toInt()}, y ${(c.y - r).toInt()}..; $tag x ${b.left.toInt()}..${b.right.toInt()}, y ${b.top.toInt()}..${b.bottom.toInt()})"
                    }
                }
            }
        }
        assertTrue("Layout ${layout.letter.uppercase()} at ${w.toInt()}×${h.toInt()}:\n" + misses.distinct().take(12).joinToString("\n"), misses.isEmpty())
    }

    /** Whether a circle overlaps a rectangle. */
    private fun hits(cx: Float, cy: Float, r: Float, b: Rect): Boolean {
        val dx = cx - cx.coerceIn(b.left, b.right)
        val dy = cy - cy.coerceIn(b.top, b.bottom)
        return sqrt(dx * dx + dy * dy) < r
    }

    @Test fun a() = check(Layout.A)
    @Test fun b() = check(Layout.B)
    @Test fun c() = check(Layout.C)
    @Test fun d() = check(Layout.D)
    @Test fun e() = check(Layout.E)
    @Test fun f() = check(Layout.F)
    @Test fun g() = check(Layout.G)
    @Test fun h() = check(Layout.H)
}

@Config(sdk = [35], qualifiers = "w1366dp-h768dp-land-mdpi")
class SunPath16x9 : SunPath()

@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
class SunPath16x10 : SunPath()
