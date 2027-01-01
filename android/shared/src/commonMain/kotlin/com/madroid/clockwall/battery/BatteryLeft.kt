package com.madroid.clockwall.battery

import kotlin.math.roundToInt

/** How long the battery will last, in words, as battLeft() in clock-wall.html: "about 5 h left". */
object BatteryLeft {
    fun text(minutes: Int?): String? {
        val m = minutes ?: return null
        if (m <= 0) return null
        if (m < 15) return "under 15 min left"
        if (m < 58) return "about ${minOf(55, (m / 5.0).roundToInt() * 5)} min left"
        if (m >= 2880) return "over 2 days left"
        if (m >= 600) return "about ${(m / 60.0).roundToInt()} h left"
        val half = (m / 30.0).roundToInt()
        return "about ${half / 2}${if (half % 2 == 1) "½" else ""} h left"
    }
}

/**
 * Estimates the minutes left on battery from how fast the level has been falling since the charger
 * came out. Android has no public "time left" figure, so this watches the level: it needs a drop of
 * at least [MIN_DROP] points over [MIN_SPAN_MS] before it gives a number, and then uses the last
 * [WINDOW_MS] (at least the last 3 readings) so the estimate follows what the tablet is doing now. Plugging in starts it over.
 */
class DrainEstimate {
    private class Sample(val atMs: Long, val percent: Int)
    private val samples = ArrayDeque<Sample>()

    /** Call on every battery reading; [nowMs] must be a monotonic clock. Returns minutes left, or null. */
    fun update(nowMs: Long, percent: Int, onBattery: Boolean): Int? {
        if (!onBattery) { samples.clear(); return null }
        val last = samples.lastOrNull()
        if (last != null && percent > last.percent) samples.clear()      // went up: a new run
        if (last == null || percent != last.percent) samples.addLast(Sample(nowMs, percent))
        while (samples.size > KEEP && nowMs - samples.first().atMs > WINDOW_MS) samples.removeFirst()
        val first = samples.first()
        val newest = samples.last()
        val drop = first.percent - newest.percent
        val span = newest.atMs - first.atMs
        if (drop < MIN_DROP || span < MIN_SPAN_MS) return null
        val perMinute = drop / (span / 60_000.0)
        return (newest.percent / perMinute).roundToInt()
    }

    companion object {
        const val MIN_DROP = 2
        const val MIN_SPAN_MS = 10 * 60_000L
        const val WINDOW_MS = 60 * 60_000L
        private const val KEEP = 3
    }
}
