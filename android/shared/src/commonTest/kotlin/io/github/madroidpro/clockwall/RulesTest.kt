package io.github.madroidpro.clockwall

import io.github.madroidpro.clockwall.events.Labels
import io.github.madroidpro.clockwall.model.Location
import io.github.madroidpro.clockwall.model.WallClock
import io.github.madroidpro.clockwall.sky.Sky
import io.github.madroidpro.clockwall.todo.Todo
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Rules the web comparison doesn't cover: Android-only additions and small helpers. */
class RulesTest {
    private fun zone(id: String) = WallClock(TimeZoneContext.System.get(id))
    private fun near(expectedHours: Double, actual: Double, minutes: Double, what: String) =
        assertTrue(abs(expectedHours - actual) * 60 <= minutes, "$what: expected about $expectedHours h, got $actual h")

    @Test
    fun offlineSunriseAndSunsetAreCloseToPublishedTimes() {
        // London, midsummer 2026: about 04:43 and 21:21 BST
        val london = zone("Europe/London")
        val s = Sky.computeSun(LocalDate(2026, 6, 21), Location(51.5074, -0.1278, "London"), london)!!
        near(4 + 43 / 60.0, s.sunrise, 3.0, "London sunrise")
        near(21 + 21 / 60.0, s.sunset, 3.0, "London sunset")
        // Bengaluru, 9 March 2026: about 06:33 and 18:29 IST
        val blr = zone("Asia/Kolkata")
        val b = Sky.computeSun(LocalDate(2026, 3, 9), Location(12.9716, 77.5946, "Bengaluru"), blr)!!
        near(6 + 33 / 60.0, b.sunrise, 4.0, "Bengaluru sunrise")
        near(18 + 29 / 60.0, b.sunset, 4.0, "Bengaluru sunset")
        // Polar night: no sunrise at all
        assertNull(Sky.computeSun(LocalDate(2026, 12, 21), Location(78.22, 15.65, "Longyearbyen"), zone("Arctic/Longyearbyen")))
    }

    @Test
    fun sunTimesFallBackToTheLocationBeforeTheFixedDefault() {
        val blr = zone("Asia/Kolkata")
        val noon = blr.ms(2026, 2, 9, 12, 0)
        assertEquals(Sky.DEFAULT_SUN, Sky.sunTimes(null, noon, blr))
        val s = Sky.sunTimes(null, noon, blr, Location(12.9716, 77.5946, "Bengaluru"))
        near(6.55, s.sunrise, 4.0, "computed sunrise")
    }

    @Test
    fun tickingAndUntickingAnItem() {
        val t1 = Todo.toggle(emptyMap(), "bring milk", 1000L)
        assertEquals(mapOf("bring milk" to 1000L), t1)
        assertEquals(emptyMap(), Todo.toggle(t1, "bring milk", 2000L))
    }

    @Test
    fun clockFaceAndDateLine() {
        val c = zone("Asia/Kolkata")
        val t = c.ms(2026, 2, 9, 0, 5)
        assertEquals("12:05", Labels(c, false).clockFace(t))
        assertEquals("00:05", Labels(c, true).clockFace(t))
        assertEquals("Monday, 9 March", Labels(c, false).dateLine(t))
    }

    @Test
    fun moonShapeFollowsThePhase() {
        assertEquals(false, Sky.moonShape(0.01).visible)
        val waxingCrescent = Sky.moonShape(0.15)
        assertTrue(waxingCrescent.visible && waxingCrescent.waxing && waxingCrescent.innerSweep == 0)
        val waningGibbous = Sky.moonShape(0.65)
        assertTrue(!waningGibbous.waxing && waningGibbous.innerSweep == 0)
    }
}
