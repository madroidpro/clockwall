package com.madroid.clockwall

import com.madroid.clockwall.battery.BatteryLeft
import com.madroid.clockwall.battery.DrainEstimate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BatteryLeftTest {
    private val min = 60_000L

    @Test fun wording() {
        assertNull(BatteryLeft.text(null))
        assertNull(BatteryLeft.text(0))
        assertEquals("under 15 min left", BatteryLeft.text(9))
        assertEquals("about 40 min left", BatteryLeft.text(41))
        assertEquals("about 55 min left", BatteryLeft.text(57))
        assertEquals("about 1 h left", BatteryLeft.text(58))
        assertEquals("about 1½ h left", BatteryLeft.text(80))
        assertEquals("about 5 h left", BatteryLeft.text(290))
        assertEquals("about 12 h left", BatteryLeft.text(700))
        assertEquals("over 2 days left", BatteryLeft.text(3000))
    }

    @Test fun noNumberUntilTheLevelHasFallenForAWhile() {
        val e = DrainEstimate()
        assertNull(e.update(0, 80, onBattery = true))
        assertNull(e.update(6 * min, 79, onBattery = true))
        assertNull(e.update(8 * min, 78, onBattery = true))        // 2 points, but only 8 minutes
        assertEquals(780, e.update(12 * min, 77, onBattery = true)) // 3 points in 12 min: 77 / 0.25 per min
    }

    @Test fun followsTheRecentRateAndStartsOverWhenPluggedIn() {
        val e = DrainEstimate()
        var t = 0L
        for (p in 90 downTo 80) { e.update(t, p, true); t += 30 * min }   // slow: 1 point per 30 min
        for (p in 79 downTo 60) { e.update(t, p, true); t += 5 * min }    // then fast: 1 point per 5 min
        val fast = e.update(t, 59, true)!!
        assertEquals(true, fast in 280..340, "got $fast")               // 59 points at ~5 min each, not 30
        assertNull(e.update(t + min, 59, onBattery = false))
        assertNull(e.update(t + 2 * min, 59, onBattery = true))
    }
}
