package com.madroid.clockwall.events

import com.madroid.clockwall.calendar.Ical
import com.madroid.clockwall.model.Event
import com.madroid.clockwall.model.WallClock
import com.madroid.clockwall.people.People
import com.madroid.clockwall.todo.Todo

/**
 * The downloaded calendars, kept whole so any stretch of time can be expanded: the family calendar ([family],
 * may be null) and each person's ([people], in the order of [names]; null if not downloaded yet).
 */
data class CalendarSource(
    val family: String?,
    val people: List<String?> = emptyList(),
    val names: List<String> = emptyList(),
    val matchNames: Boolean = true,
) {
    val isEmpty: Boolean get() = family == null && people.all { it == null }

    /** Every calendar's events from [from] to [to], merged, as `expandRange()` in the web version. */
    fun expand(from: Long, to: Long, clock: WallClock): List<Event> {
        val ical = Ical(clock)
        val groups = ArrayList<People.Group>()
        groups += People.Group(-1, family?.let { CalendarData.cleanTitles(ical.expand(it, from, to)) } ?: emptyList())
        people.forEachIndexed { i, ics -> groups += People.Group(i, ics?.let { CalendarData.cleanTitles(ical.expand(it, from, to)) } ?: emptyList()) }
        return People.merge(groups, names, matchNames)
    }

    override fun toString() = "CalendarSource(${people.size} people)"
}

/** One day in the month view. */
data class MonthDay(val start: Long, val end: Long, val inMonth: Boolean, val events: List<Event>)

/** A month as the month view shows it, as `buildMonth()` in the web version: whole weeks, Monday first. */
data class Month(val year: Int, val month0: Int, val weeks: Int, val from: Long, val days: List<MonthDay>) {

    /** The events in the month itself, each once, for the count in the heading. */
    fun eventsInMonth(filter: (Event) -> Boolean = { true }): List<Event> =
        days.filter { it.inMonth }.flatMap { it.events }.filter(filter).distinct()

    companion object {
        /** The weeks that show month [m0] of [y]: how many days of the last month lead in, and how many weeks (4 to 6). */
        fun grid(y: Int, m0: Int): Pair<Int, Int> {
            val lead = (WallClock.weekdayOf(y, m0, 1) + 6) % 7
            val n = WallClock.daysInMonth(y, m0)
            return lead to (lead + n + 6) / 7
        }

        /** Each day of the grid with the [events] on it (not To-do lists); an event shows on each day it covers. */
        fun build(events: List<Event>, y: Int, m0: Int, clock: WallClock): Month {
            val first = WallClock.normalDate(y, m0, 1)
            val year = first.year
            val month = first.month.ordinal
            val (lead, weeks) = grid(year, month)
            val shown = events.filterNot { Todo.isTodoTitle(it.title) }
            val days = (0 until weeks * 7).map { i ->
                val start = clock.ms(year, month, 1 - lead + i)
                val end = clock.ms(year, month, 2 - lead + i)
                val inMonth = WallClock.normalDate(year, month, 1 - lead + i).month.ordinal == month
                MonthDay(start, end, inMonth, shown.filter { e -> e.start < end && maxOf(e.end, e.start + 1) > start })
            }
            return Month(year, month, weeks, days.first().start, days)
        }

        /** The month, worked out from the whole calendar files, as `monthView()`. */
        fun load(source: CalendarSource, y: Int, m0: Int, clock: WallClock): Month {
            val first = WallClock.normalDate(y, m0, 1)
            val (lead, weeks) = grid(first.year, first.month.ordinal)
            val from = clock.ms(first.year, first.month.ordinal, 1 - lead)
            val to = clock.ms(first.year, first.month.ordinal, 1 - lead + weeks * 7)
            return build(source.expand(from, to, clock), first.year, first.month.ordinal, clock)
        }
    }
}
