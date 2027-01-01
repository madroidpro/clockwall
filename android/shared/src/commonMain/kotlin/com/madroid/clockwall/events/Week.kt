package com.madroid.clockwall.events

import com.madroid.clockwall.calendar.Ical
import com.madroid.clockwall.model.CountdownMode
import com.madroid.clockwall.model.DAY_MS
import com.madroid.clockwall.model.Event
import com.madroid.clockwall.model.JS_WS
import com.madroid.clockwall.model.WallClock
import com.madroid.clockwall.model.jsRound
import com.madroid.clockwall.people.People
import com.madroid.clockwall.todo.Todo
import com.madroid.clockwall.weather.Weather
import com.madroid.clockwall.weather.WeatherData

/** The calendar as the wall uses it: this week's events, today's to-do events and the countdown pool. */
data class CalendarData(
    val events: List<Event>,
    val todoEvents: List<Event>,
    val countdownEvents: List<Event>,
) {
    companion object {
        /** Events starting within 7 days are shown. */
        const val WEEK_MS = 7 * DAY_MS
        /** Countdowns look this far ahead. */
        const val COUNTDOWN_AHEAD_MS = 90 * DAY_MS

        val EMPTY = CalendarData(emptyList(), emptyList(), emptyList())

        // A * or star at the start or end of a title marks an event for a countdown
        private val MARK = Regex("^$JS_WS*[*\u2605\u2b50]+$JS_WS*|$JS_WS*[*\u2605\u2b50]+$JS_WS*$")

        fun cleanTitles(list: List<Event>): List<Event> = list.map { e ->
            val clean = e.title.replace(MARK, "")
            e.copy(title = clean.ifEmpty { "(No title)" }, marked = clean != e.title)
        }

        /** The same steps as `useCalendar()` in the web version, with just the family calendar. */
        fun from(ics: String, now: Long, clock: WallClock): CalendarData = from(ics, emptyList(), emptyList(), true, now, clock)

        /**
         * The same steps as `useCalendar()` in the web version: the family calendar ([family], may be null) and
         * each person's ([people], in the same order as [names]; null if not downloaded yet), merged by [People.merge].
         */
        fun from(family: String?, people: List<String?>, names: List<String>, matchNames: Boolean, now: Long, clock: WallClock): CalendarData {
            val ical = Ical(clock)
            val from = clock.midnight(now)
            fun window(to: Long): List<Event> {
                val groups = ArrayList<People.Group>()
                groups += People.Group(-1, family?.let { cleanTitles(ical.expand(it, from, to)) } ?: emptyList())
                people.forEachIndexed { i, ics -> groups += People.Group(i, ics?.let { cleanTitles(ical.expand(it, from, to)) } ?: emptyList()) }
                return People.merge(groups, names, matchNames)
            }
            val all = window(now + WEEK_MS)
            val (todos, events) = all.partition { Todo.isTodoTitle(it.title) }
            val ahead = window(from + COUNTDOWN_AHEAD_MS).filterNot { Todo.isTodoTitle(it.title) }
            return CalendarData(events, todos, ahead)
        }
    }
}

/** One day of the week view, with its events and forecast. */
data class WeekDay(val start: Long, val end: Long, val events: List<Event>, val weather: DayWeather?)

data class DayWeather(val code: Int?, val max: Int, val min: Int, val rainChance: Double?)

/** The next 7 days, as `buildWeek()` in the web version. */
data class Week(
    val now: Long,
    val today: Long,
    val upcoming: List<Event>,
    val days: List<WeekDay>,
    val current: Weather.Now?,
    val hasWeather: Boolean,
) {
    /**
     * Which single event to show: 1) in progress now, 2) starting later today,
     * 3) all-day today (multi-day trips too), 4) the next one on a later day.
     */
    fun nextEvent(): Event? {
        val tomorrow = today + DAY_MS
        upcoming.firstOrNull { !it.allDay && it.start <= now && it.end > now }?.let { return it }
        upcoming.firstOrNull { !it.allDay && it.start >= now && it.start < tomorrow }?.let { return it }
        upcoming.firstOrNull { it.allDay && it.start < tomorrow && it.end > now }?.let { return it }
        upcoming.firstOrNull { it.start >= now }?.let { return it }
        return upcoming.firstOrNull()
    }

    /** The small line above the next event: "Now · until 9:15 am", "Next · Tomorrow, 10 am". */
    fun nextKicker(ev: Event, labels: Labels): String {
        val s = maxOf(ev.start, today)
        val d = labels.clock.dayDiff(s, today)
        if (ev.start < now) return if (ev.allDay) "Today · all day" else "Now · until " + labels.time(ev.end)
        val whenText = if (ev.allDay) "all day" else labels.time(ev.start)
        if (d <= 0) return "Next · " + (if (ev.allDay) "today, all day" else whenText)
        return "Next · " + (if (d == 1) "Tomorrow" else Labels.DAYS[labels.clock.weekday(s)]) + ", " + whenText
    }

    companion object {
        fun build(
            events: List<Event>,
            weather: WeatherData?,
            hasAir: Boolean,
            showWeather: Boolean,
            now: Long,
            clock: WallClock,
        ): Week {
            val today = clock.midnight(now)
            val up = events.filter { (it.end > now || it.start >= now) && it.start < now + CalendarData.WEEK_MS }
            val p = clock.parts(now)
            val starts = (0..7).map { clock.ms(p.year, p.month.ordinal, p.day + it) }
            val dayEvents = List(7) { mutableListOf<Event>() }
            // An event shows on each day it covers (multi-day trips too)
            for (e in up) {
                for (j in 0 until 7) {
                    val st = e.start
                    val en = maxOf(e.end, e.start + 1)
                    if (st < starts[j + 1] && en > starts[j] && (if (j == 0) en > now || st >= now else true)) dayEvents[j].add(e)
                }
            }
            val wx = arrayOfNulls<DayWeather>(7)
            val daily = weather?.forecast?.daily
            val times = daily?.time
            if (daily != null && times != null) {
                for (i in times.indices) {
                    val wd = clock.stamp(times[i]) ?: continue
                    for (j in 0 until 7) {
                        if (wd == starts[j]) {
                            wx[j] = DayWeather(
                                code = daily.weatherCode?.getOrNull(i),
                                max = jsRound(daily.max?.getOrNull(i) ?: 0.0).toInt(),
                                min = jsRound(daily.min?.getOrNull(i) ?: 0.0).toInt(),
                                rainChance = daily.rainChance?.getOrNull(i),
                            )
                        }
                    }
                }
            }
            val cur = if (times != null) Weather.current(weather, now) else null
            val days = (0 until 7).map { WeekDay(starts[it], starts[it + 1], dayEvents[it], wx[it]) }
            return Week(now, today, up, days, cur, showWeather && (cur != null || days[0].weather != null || hasAir))
        }
    }
}

/** One countdown chip: "3 days" (or "Today"), the title, and "Thu 12 Mar" (or "Tomorrow"). */
data class Countdown(val event: Event, val days: Int, val big: String, val unit: String?, val whenText: String)

object Countdowns {
    private fun eligible(e: Event, mode: CountdownMode) = if (mode == CountdownMode.MARK) e.marked else e.allDay

    /** The first countdown event, as `firstCountdown()` in the web version. */
    fun first(pool: List<Event>, today: Long, mode: CountdownMode, clock: WallClock): Event? {
        if (mode == CountdownMode.OFF) return null
        return pool.firstOrNull { eligible(it, mode) && clock.midnight(it.start) >= today }
    }

    /** "Today", "1 day" or "12 days". */
    fun text(e: Event, today: Long, clock: WallClock): String {
        val d = clock.dayDiff(e.start, today)
        return if (d <= 0) "Today" else if (d == 1) "1 day" else "$d days"
    }

    /** Up to [max] chips (1 in layout D, else 2), the next one of each repeating event only. */
    fun chips(pool: List<Event>, today: Long, mode: CountdownMode, max: Int, clock: WallClock): List<Countdown> {
        if (mode == CountdownMode.OFF) return emptyList()
        val seen = HashSet<String>()
        val picked = mutableListOf<Event>()
        for (e in pool) {
            if (picked.size >= max) break
            if (!eligible(e, mode)) continue
            if (clock.midnight(e.start) < today) continue   // already started
            if (!seen.add(e.title)) continue                // next one of a repeat only
            picked.add(e)
        }
        return picked.map { ev ->
            val days = clock.dayDiff(ev.start, today)
            val p = clock.parts(ev.start)
            val whenText = if (days == 1) "Tomorrow"
            else Labels.DAYS[clock.weekday(ev.start)].take(3) + " " + p.day + " " + Labels.MONTHS[p.month.ordinal].take(3)
            if (days == 0) Countdown(ev, 0, "Today", null, whenText)
            else Countdown(ev, days, "$days", if (days == 1) "day" else "days", whenText)
        }
    }
}
