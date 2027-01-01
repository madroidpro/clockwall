package com.madroid.clockwall.events

import com.madroid.clockwall.model.Event
import com.madroid.clockwall.model.WallClock

/** Time and day wording, as the helpers at the top of the web version's script. */
class Labels(val clock: WallClock, val h24: Boolean) {

    fun pad(n: Int): String = if (n < 10) "0$n" else "$n"

    /** A month cell's start time, as `shortTime()`: "4:30p", "9a", or "16:30" in 24-hour mode. */
    fun shortTime(t: Long): String {
        val p = clock.parts(t)
        if (h24) return pad(p.hour) + ":" + pad(p.minute)
        return "${if (p.hour % 12 == 0) 12 else p.hour % 12}" + (if (p.minute != 0) ":" + pad(p.minute) else "") + (if (p.hour < 12) "a" else "p")
    }

    /** "9 am", "9:30 am" ("9:00 am" when [full]), or "09:30" in 24-hour mode. */
    fun time(t: Long, full: Boolean = false): String {
        val p = clock.parts(t)
        val h = p.hour
        val m = p.minute
        if (h24) return pad(h) + ":" + pad(m)
        val s = if (h % 12 == 0) 12 else h % 12
        return "$s" + (if (m != 0 || full) ":" + pad(m) else "") + " " + (if (h < 12) "am" else "pm")
    }

    /** "All day", "10:00 – 11:00 am", "11:30 am – 1:00 pm" or "09:00 – 10:00". */
    fun range(ev: Event): String {
        if (ev.allDay) return "All day"
        if (ev.end <= ev.start) return time(ev.start)
        if (h24) return time(ev.start) + " – " + time(ev.end)
        var a = time(ev.start, true)
        val b = time(ev.end, true)
        if ((clock.parts(ev.start).hour < 12) == (clock.parts(ev.end).hour < 12)) a = a.replace(AM_PM, "")
        return "$a – $b"
    }

    /** "Today", "Tomorrow" or "Thursday 12". */
    fun day(t: Long, today: Long): String {
        val diff = clock.dayDiff(t, today)
        if (diff <= 0) return "Today"
        if (diff == 1) return "Tomorrow"
        val p = clock.parts(t)
        return DAYS[clock.weekday(t)] + " " + p.day
    }

    /** "Today", "Tomorrow" or "Thu 12". */
    fun shortDay(t: Long, today: Long): String {
        val diff = clock.dayDiff(t, today)
        return if (diff <= 0) "Today" else if (diff == 1) "Tomorrow" else DAYS[clock.weekday(t)].take(3) + " " + clock.parts(t).day
    }

    /** "Today", "Tomorrow" or "Thu 12 Mar". */
    fun longDay(t: Long, today: Long): String {
        val diff = clock.dayDiff(t, today)
        if (diff <= 0) return "Today"
        if (diff == 1) return "Tomorrow"
        val p = clock.parts(t)
        return DAYS[clock.weekday(t)].take(3) + " " + p.day + " " + MONTHS[p.month.ordinal].take(3)
    }

    /** "All day", "Now" or the start time. */
    fun whenText(ev: Event, now: Long): String = if (ev.allDay) "All day" else if (ev.start <= now) "Now" else time(ev.start)

    /** An hour for the rain alert: "3 pm" or "15:00". */
    fun hour(t: Long): String = if (h24) pad(clock.parts(t).hour) + ":00" else time(t)

    /** The clock itself: "9:05" (12-hour, no am/pm) or "09:05". */
    fun clockFace(t: Long): String {
        val p = clock.parts(t)
        var h = p.hour
        if (!h24) { h %= 12; if (h == 0) h = 12 }
        return (if (h24) pad(h) else "$h") + ":" + pad(p.minute)
    }

    /** "Monday, 9 March". */
    fun dateLine(t: Long): String {
        val p = clock.parts(t)
        return DAYS[clock.weekday(t)] + ", " + p.day + " " + MONTHS[p.month.ordinal]
    }

    companion object {
        val DAYS = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        private val AM_PM = Regex(" (am|pm)$")
    }
}
