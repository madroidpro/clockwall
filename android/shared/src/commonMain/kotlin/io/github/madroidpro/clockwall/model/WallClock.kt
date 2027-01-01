package io.github.madroidpro.clockwall.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.floor
import kotlin.time.Instant

const val MINUTE_MS = 60_000L
const val HOUR_MS = 3_600_000L
const val DAY_MS = 86_400_000L

/**
 * Local-time arithmetic that behaves like JavaScript's `Date` in the web version:
 * months are 0-based, out-of-range days and months carry over, and a local time
 * that doesn't exist (a daylight-saving gap) moves forward. Times are epoch milliseconds.
 */
class WallClock(val zone: TimeZone) {

    /** Like `new Date(y, m0, d, h, mi, s).getTime()`. */
    fun ms(y: Int, m0: Int, d: Int, h: Int = 0, mi: Int = 0, s: Int = 0): Long {
        val date = normalDate(y, m0, d)
        var secs = h * 3600L + mi * 60L + s
        val carry = floorDiv(secs, 86_400L)
        secs -= carry * 86_400L
        val day = if (carry == 0L) date else date.plus(carry, DateTimeUnit.DAY)
        val time = LocalTime((secs / 3600).toInt(), (secs % 3600 / 60).toInt(), (secs % 60).toInt())
        // JavaScript's Date uses the offset from before a daylight-saving change: a time in the
        // spring gap moves forward, and a repeated autumn time takes the earlier of the two.
        return LocalDateTime(day, time).toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
    }

    /** The local date and time of [t]. */
    fun parts(t: Long): LocalDateTime = Instant.fromEpochMilliseconds(t).toLocalDateTime(zone)

    /** Day of the week, 0 = Sunday, like `getDay()`. */
    fun weekday(t: Long): Int = parts(t).date.dayOfWeek.isoDayNumber % 7

    /** Local midnight at the start of the day that holds [t]. */
    fun midnight(t: Long): Long {
        val d = parts(t).date
        return ms(d.year, d.month.ordinal, d.day)
    }

    /** Whole days from [today] (a midnight) to the day of [t], like `dayDiff` in the web version. */
    fun dayDiff(t: Long, today: Long): Int = jsRound((midnight(t) - today) / DAY_MS.toDouble()).toInt()

    /** Reads "2026-03-09" or "2026-03-09 18:00:00" as local time, like `stamp()`. */
    fun stamp(v: String?): Long? {
        val m = STAMP.find(v ?: return null) ?: return null
        val g = m.groupValues
        return ms(g[1].toInt(), g[2].toInt() - 1, g[3].toInt(), g[4].toIntOr0(), g[5].toIntOr0(), g[6].toIntOr0())
    }

    /** Reads an Open-Meteo time like "2026-03-09T14:00" as local time, like `isoLocal()`. */
    fun isoLocal(v: String?): Long? {
        val m = ISO.find(v ?: return null) ?: return null
        val g = m.groupValues
        return ms(g[1].toInt(), g[2].toInt() - 1, g[3].toInt(), g[4].toInt(), g[5].toInt())
    }

    companion object {
        private val STAMP = Regex("^(\\d+)-(\\d+)-(\\d+)(?: (\\d+):(\\d+):(\\d+))?")
        private val ISO = Regex("^(\\d+)-(\\d+)-(\\d+)T(\\d+):(\\d+)")
        private fun String.toIntOr0() = if (isEmpty()) 0 else toInt()

        /** The calendar date (y, m0, d) with overflow carried, like the date part of `new Date(y, m0, d)`. */
        fun normalDate(y: Int, m0: Int, d: Int): LocalDate {
            val yy = y + floorDiv(m0.toLong(), 12L).toInt()
            val mm = m0 - floorDiv(m0.toLong(), 12L).toInt() * 12
            val first = LocalDate(yy, mm + 1, 1)
            return if (d == 1) first else first.plus(d - 1, DateTimeUnit.DAY)
        }

        /** Days in month m0 of year y, like `new Date(y, m0 + 1, 0).getDate()`. */
        fun daysInMonth(y: Int, m0: Int): Int = normalDate(y, m0 + 1, 0).day

        /** Day of the week of a calendar date, 0 = Sunday. */
        fun weekdayOf(y: Int, m0: Int, d: Int): Int = normalDate(y, m0, d).dayOfWeek.isoDayNumber % 7

        /** Like `Date.UTC(...)`. */
        fun utcMs(y: Int, m0: Int, d: Int, h: Int, mi: Int, s: Int): Long = WallClock(TimeZone.UTC).ms(y, m0, d, h, mi, s)
    }
}

/** JavaScript's `Math.round`: halves round up, towards positive infinity. */
fun jsRound(v: Double): Double = floor(v + 0.5)

fun floorDiv(a: Long, b: Long): Long {
    val q = a / b
    return if ((a % b != 0L) && ((a < 0) != (b < 0))) q - 1 else q
}

/** JavaScript's `parseInt(s, 10)`: leading digits after optional spaces and sign, or null (NaN). */
fun jsParseInt(s: String?): Int? {
    val m = Regex("^$JS_WS*([+-]?\\d+)").find(s ?: return null) ?: return null
    return m.groupValues[1].toLongOrNull()?.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())?.toInt()
}

/**
 * JavaScript's `\s`, which also matches Unicode spaces such as the non-breaking space.
 * The JVM's `\s` matches ASCII only, so every regex ported from the web version uses this.
 */
const val JS_WS_CHARS = "\\t\\n\\u000B\\f\\r \\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff"
const val JS_WS = "[$JS_WS_CHARS]"
