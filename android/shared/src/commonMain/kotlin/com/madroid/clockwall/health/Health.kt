package com.madroid.clockwall.health

import com.madroid.clockwall.model.DAY_MS
import com.madroid.clockwall.model.Event
import com.madroid.clockwall.model.WallClock
import com.madroid.clockwall.people.People
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/*
 * Healthcare (Android only): a medicine schedule for the household. Medicines are typed in on the tablet, or come
 * from calendar events whose title starts with 💊 ("💊 Sam: Cough syrup 5 ml"). Each dose can be ticked taken or
 * skipped; one that isn't ticked within 2 hours of its time counts as missed. Nothing here touches the network.
 */

enum class Food(val key: String, val label: String) {
    BEFORE("before", "Before food"), WITH("with", "With food"), AFTER("after", "After food"), ANY("any", "Doesn't matter");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: ANY }
}

/** Which days a medicine is taken: every day, some days of the week, or every other day from its start. */
enum class DayRule(val key: String) {
    EVERY("every"), WEEKDAYS("weekdays"), OTHER("other");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: EVERY }
}

/**
 * A medicine typed in on the tablet. [who] is a name (a person from People, or anyone). [times] are minutes after
 * midnight. [end] is the last day, or null while it's ongoing. [supply] is how much is left, in the dose's units.
 */
data class Medicine(
    val id: String,
    val name: String,
    val dose: String,
    val who: String,
    val times: List<Int>,
    val food: Food = Food.ANY,
    val rule: DayRule = DayRule.EVERY,
    /** 0 = Sunday, as [WallClock.weekday]; used when [rule] is [DayRule.WEEKDAYS]. */
    val weekdays: Set<Int> = emptySet(),
    val start: LocalDate,
    val end: LocalDate? = null,
    val note: String = "",
    val supply: Double? = null,
    val warnDays: Int = 3,
) {
    override fun toString() = "Medicine($id)"

    fun takenOn(day: LocalDate): Boolean {
        if (day < start || (end != null && day > end)) return false
        return when (rule) {
            DayRule.EVERY -> true
            DayRule.OTHER -> start.daysUntil(day) % 2 == 0
            DayRule.WEEKDAYS -> (day.dayOfWeek.ordinal + 1) % 7 in weekdays
        }
    }

    /** Doses a day on average, for how long the supply lasts. */
    val perDay: Double
        get() = times.size * when (rule) {
            DayRule.EVERY -> 1.0
            DayRule.OTHER -> 0.5
            DayRule.WEEKDAYS -> weekdays.size / 7.0
        }
}

/** One dose to take. [key] names it for ticks: the same dose always has the same key. */
data class Dose(
    val key: String,
    val name: String,
    val dose: String,
    val who: String,
    val time: Long,
    val food: Food,
    val note: String = "",
    val medicineId: String? = null,
    val fromCalendar: Boolean = false,
    /** "day 3 of 5" for a course with an end. */
    val courseDay: Pair<Int, Int>? = null,
) {
    override fun toString() = "Dose(at $time)"   // the key can hold an event title: health data stays out of logs
}

enum class Mark(val key: String) { TAKEN("taken"), SKIPPED("skipped");
    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
}

/** A tick: taken or skipped, and when it was ticked. */
data class Tick(val mark: Mark, val at: Long)

enum class DoseStatus { TAKEN, SKIPPED, DUE, MISSED, LATER }

object Health {
    /** A dose not ticked this long after its time counts as missed. */
    const val DUE_FOR_MS = 2 * 60 * 60_000L
    /** Ticks are forgotten after this long. */
    const val KEEP_MS = 30 * DAY_MS

    private const val PILL = "\uD83D\uDC8A"

    /** Whether an event is a medicine: its title starts with 💊. */
    fun isMedicineTitle(title: String): Boolean = title.trimStart().startsWith(PILL)

    private val DOSE = Regex(
        "^(.*?)\\s+((?:\\d+(?:[.,]\\d+)?|½|¼|¾)\\s*(?:ml|mg|mcg|g|iu|units?|tablets?|tabs?|capsules?|caps?|drops?|puffs?|sachets?|spoons?|tsp|tbsp)\\b.*)$",
        RegexOption.IGNORE_CASE,
    )
    private val FOOD = listOf(
        Food.BEFORE to Regex("\\bbefore (food|meals?|breakfast|lunch|dinner|eating)\\b", RegexOption.IGNORE_CASE),
        Food.AFTER to Regex("\\bafter (food|meals?|breakfast|lunch|dinner|eating)\\b", RegexOption.IGNORE_CASE),
        Food.WITH to Regex("\\bwith (food|meals?|breakfast|lunch|dinner)\\b", RegexOption.IGNORE_CASE),
    )

    /** Splits "Cough syrup 5 ml" into the medicine and its dose. */
    fun splitDose(text: String): Pair<String, String> {
        val t = text.trim()
        val m = DOSE.find(t) ?: return t to ""
        return m.groupValues[1].trim() to m.groupValues[2].trim()
    }

    /** How much one dose is, in its units: "2 tablets" is 2, "½ tablet" is 0.5, "5 ml" is 5. Null if it has no number. */
    fun amount(dose: String): Double? {
        val m = Regex("(\\d+(?:[.,]\\d+)?|½|¼|¾)").find(dose) ?: return null
        return when (val v = m.value) { "½" -> 0.5; "¼" -> 0.25; "¾" -> 0.75; else -> v.replace(',', '.').toDoubleOrNull() }
    }

    /**
     * A 💊 calendar event as a dose, or null if it isn't one. Whose it is: the name after 💊 ("💊 Sam: …", any of
     * [names]), else the event's own calendar ([Event.who]), else nobody in particular.
     */
    fun fromEvent(e: Event, names: List<String>): Dose? {
        if (!isMedicineTitle(e.title) || e.allDay) return null
        var rest = e.title.trimStart().removePrefix(PILL).removePrefix("\uFE0F").trim()
        var who = e.who.firstOrNull()?.let { names.getOrNull(it) } ?: ""
        for (n in names) {
            val after = People.namePrefix(rest, n) ?: continue
            who = n; rest = after.trim(); break
        }
        if (rest.isEmpty()) return null
        val (name, dose) = splitDose(rest)
        val desc = e.desc.trim()
        val food = FOOD.firstOrNull { it.second.containsMatchIn(desc) }?.first ?: Food.ANY
        val note = desc.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
            ?.let { FOOD.fold(it) { acc, f -> acc.replace(f.second, "") }.trim().trim('.', ',', ' ') }
            ?.take(80).orEmpty()
        return Dose("cal|${e.title}|${e.start}", name, dose, who, e.start, food, note, fromCalendar = true)
    }

    /** The doses of [medicines] on the day starting at [dayStart], and the 💊 [events] that day, in time order. */
    fun dosesOn(dayStart: Long, medicines: List<Medicine>, events: List<Event>, names: List<String>, clock: WallClock): List<Dose> {
        val date = clock.parts(dayStart).date
        val out = ArrayList<Dose>()
        for (m in medicines) {
            if (!m.takenOn(date)) continue
            val course = m.end?.let { end ->
                if (m.rule == DayRule.EVERY) (m.start.daysUntil(date) + 1) to (m.start.daysUntil(end) + 1) else null
            }
            for (minute in m.times.distinct().sorted()) {
                val t = clock.ms(date.year, date.month.ordinal, date.day, minute / 60, minute % 60)
                out += Dose("med|${m.id}|$date|$minute", m.name, m.dose, m.who, t, m.food, m.note, medicineId = m.id, courseDay = course)
            }
        }
        val end = clock.ms(date.year, date.month.ordinal, date.day + 1)
        for (e in events) {
            if (e.start < dayStart || e.start >= end) continue
            fromEvent(e, names)?.let { d -> if (out.none { it.key == d.key }) out += d }
        }
        return out.sortedWith(compareBy<Dose> { it.time }.thenBy { it.who.lowercase() }.thenBy { it.name.lowercase() })
    }

    fun status(d: Dose, ticks: Map<String, Tick>, now: Long): DoseStatus = when (ticks[d.key]?.mark) {
        Mark.TAKEN -> DoseStatus.TAKEN
        Mark.SKIPPED -> DoseStatus.SKIPPED
        null -> when {
            now < d.time -> DoseStatus.LATER
            now < d.time + DUE_FOR_MS -> DoseStatus.DUE
            else -> DoseStatus.MISSED
        }
    }

    /** "Morning", "Afternoon", "Evening" or "Night", from the time of day. */
    fun slot(minute: Int): String = when {
        minute < 12 * 60 -> "Morning"
        minute < 17 * 60 -> "Afternoon"
        minute < 21 * 60 -> "Evening"
        else -> "Night"
    }

    /** About how many days [m]'s supply lasts, or null if it isn't counted. */
    fun daysLeft(m: Medicine): Double? {
        val left = m.supply ?: return null
        val per = amount(m.dose) ?: 1.0
        if (m.perDay <= 0.0) return null
        return left / (per * m.perDay)
    }

    fun runningLow(m: Medicine): Boolean = daysLeft(m)?.let { it <= m.warnDays } == true

    /** [ticks] without the ones older than [KEEP_MS]. */
    fun prune(ticks: Map<String, Tick>, now: Long): Map<String, Tick> = ticks.filterValues { now - it.at < KEEP_MS }

    /** The last day of a course of [days] days from [start]. */
    fun courseEnd(start: LocalDate, days: Int): LocalDate = start.plus(DatePeriod(days = days - 1))
}
