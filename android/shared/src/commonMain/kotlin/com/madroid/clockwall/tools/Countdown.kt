package com.madroid.clockwall.tools

import kotlin.math.max

/**
 * A kitchen timer, as plain values. Times are from a clock that never jumps (Android's time since boot),
 * passed in as [now], so changing the tablet's clock or time zone doesn't change how long is left.
 *
 * Running: [endsAt] is set. Paused: [pausedLeft] is set instead.
 */
data class Countdown(
    /** How long it was set for, plus any minutes added. */
    val totalMs: Long,
    val endsAt: Long? = null,
    val pausedLeft: Long? = null,
) {
    init {
        require(totalMs > 0) { "a timer needs some time" }
        require((endsAt == null) != (pausedLeft == null)) { "a timer is either running or paused" }
    }

    val paused: Boolean get() = pausedLeft != null

    fun left(now: Long): Long = pausedLeft ?: max(0L, endsAt!! - now)

    fun isUp(now: Long): Boolean = !paused && now >= endsAt!!

    /** From 1 (just started) down to 0 (time's up). */
    fun fraction(now: Long): Float = (left(now).toDouble() / totalMs).toFloat().coerceIn(0f, 1f)

    fun pause(now: Long): Countdown = if (paused) this else Countdown(totalMs, pausedLeft = max(1L, left(now)))

    fun resume(now: Long): Countdown = if (!paused) this else Countdown(totalMs, endsAt = now + pausedLeft!!)

    /** One more minute, paused or running. The ring grows to match, so it never shows more than full. */
    fun plusMinute(now: Long): Countdown = if (paused) {
        Countdown(totalMs + MINUTE, pausedLeft = pausedLeft!! + MINUTE)
    } else {
        Countdown(max(totalMs, left(now)) + MINUTE, endsAt = max(endsAt!!, now) + MINUTE)
    }

    companion object {
        const val SECOND = 1_000L
        const val MINUTE = 60_000L
        /** The picker's limit: 99 minutes 55 seconds. */
        const val MAX_MS = 99 * MINUTE + 55 * SECOND
        val PRESET_MINUTES = listOf(1, 3, 5, 10, 15, 30)

        fun start(durationMs: Long, now: Long): Countdown = Countdown(durationMs.coerceIn(SECOND, MAX_MS), endsAt = now + durationMs.coerceIn(SECOND, MAX_MS))

        /**
         * What the digits show: "3:54", "12:05", or "1:05:00" past an hour. Seconds are rounded up,
         * so the timer shows 0:01 until it's really up, and a fresh 5-minute timer shows 5:00.
         */
        fun clock(ms: Long): String {
            val s = (ms + 999) / 1000
            val h = s / 3600
            val m = s % 3600 / 60
            val sec = (s % 60).toString().padStart(2, '0')
            return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$sec" else "$m:$sec"
        }

        /** How it was set, in words: "5 min", "12 min 30 s", "45 s", "1 h 5 min". */
        fun describe(ms: Long): String {
            val s = (ms + 500) / 1000
            val h = s / 3600
            val m = s % 3600 / 60
            val sec = s % 60
            return listOfNotNull(
                if (h > 0) "$h h" else null,
                if (m > 0) "$m min" else null,
                if (sec > 0 || s == 0L) "$sec s" else null,
            ).joinToString(" ")
        }
    }
}
