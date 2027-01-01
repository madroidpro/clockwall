package com.madroid.clockwall

import com.madroid.clockwall.tools.Countdown
import com.madroid.clockwall.tools.Countdown.Companion.MINUTE
import com.madroid.clockwall.tools.Countdown.Companion.SECOND
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CountdownTest {
    @Test fun runsDownAndIsUpAtTheEnd() {
        val c = Countdown.start(5 * MINUTE, now = 1_000)
        assertEquals(5 * MINUTE, c.left(1_000))
        assertEquals(1f, c.fraction(1_000))
        assertEquals(MINUTE, c.left(1_000 + 4 * MINUTE))
        assertFalse(c.isUp(1_000 + 5 * MINUTE - 1))
        assertTrue(c.isUp(1_000 + 5 * MINUTE))
        assertEquals(0, c.left(1_000 + 9 * MINUTE))
        assertEquals(0f, c.fraction(1_000 + 9 * MINUTE))
    }

    @Test fun pauseHoldsTheTimeAndResumeCarriesOn() {
        val c = Countdown.start(5 * MINUTE, now = 0).pause(now = 2 * MINUTE)
        assertTrue(c.paused)
        assertEquals(3 * MINUTE, c.left(now = 50 * MINUTE))
        assertFalse(c.isUp(now = 50 * MINUTE))
        val r = c.resume(now = 50 * MINUTE)
        assertEquals(53 * MINUTE, r.endsAt)
        assertEquals(c, c.pause(99))            // pausing twice changes nothing
        assertEquals(r, r.resume(99))
    }

    @Test fun aMinuteMoreGrowsTheRingToo() {
        val c = Countdown.start(5 * MINUTE, now = 0)
        val more = c.plusMinute(now = 4 * MINUTE)
        assertEquals(2 * MINUTE, more.left(4 * MINUTE))
        assertEquals(6 * MINUTE, more.totalMs)
        val paused = c.pause(4 * MINUTE).plusMinute(0)
        assertEquals(2 * MINUTE, paused.left(0))
        // From a timer that's already up, +1 min counts from now.
        val late = c.plusMinute(now = 7 * MINUTE)
        assertEquals(MINUTE, late.left(7 * MINUTE))
        assertTrue(late.fraction(7 * MINUTE) <= 1f)
    }

    @Test fun startIsKeptWithinThePickersRange() {
        assertEquals(SECOND, Countdown.start(0, 0).totalMs)
        assertEquals(Countdown.MAX_MS, Countdown.start(500 * MINUTE, 0).totalMs)
    }

    @Test fun digitsRoundUpSoZeroMeansDone() {
        assertEquals("5:00", Countdown.clock(5 * MINUTE))
        assertEquals("3:54", Countdown.clock(3 * MINUTE + 53_001))
        assertEquals("0:01", Countdown.clock(1))
        assertEquals("0:00", Countdown.clock(0))
        assertEquals("12:05", Countdown.clock(12 * MINUTE + 5 * SECOND))
        assertEquals("1:05:00", Countdown.clock(65 * MINUTE))
    }

    @Test fun describesHowItWasSet() {
        assertEquals("5 min", Countdown.describe(5 * MINUTE))
        assertEquals("12 min 30 s", Countdown.describe(12 * MINUTE + 30 * SECOND))
        assertEquals("45 s", Countdown.describe(45 * SECOND))
        assertEquals("1 h 5 min", Countdown.describe(65 * MINUTE))
    }
}
