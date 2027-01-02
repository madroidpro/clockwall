package com.madroid.clockwall.meals

import com.madroid.clockwall.model.Event
import com.madroid.clockwall.model.WallClock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/*
 * Meal plan (Android only): a week of breakfast, lunch, dinner (and snacks, if turned on). Meals are picked on the
 * tablet, repeat every week, or come from calendar events whose title starts with 🍽 ("🍽 Dinner: Pizza night").
 * Nothing here touches the network; Fill the gaps uses the household's own favourites, with two plain rules.
 */

enum class Slot(val key: String, val label: String) {
    BREAKFAST("breakfast", "Breakfast"), LUNCH("lunch", "Lunch"), DINNER("dinner", "Dinner"), SNACKS("snacks", "Snacks");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
}

/** What a meal is: a dish, yesterday's leftovers, a takeaway, eating out, or no meal at all. */
enum class Kind(val key: String, val label: String, val emoji: String) {
    DISH("dish", "", ""), LEFTOVERS("leftovers", "Leftovers", "↺"), TAKEAWAY("takeaway", "Takeaway", "🥡"),
    OUT("out", "Eating out", "🍽"), NONE("none", "No meal", "—");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: DISH }
}

/** One planned meal. [out] are the people not eating. [leftoversOf] names the dish leftovers come from. */
data class Meal(
    val dish: String,
    val emoji: String = Meals.emojiFor(dish),
    val kind: Kind = Kind.DISH,
    val out: Set<String> = emptySet(),
    val note: String = "",
    val leftoversOf: String = "",
    val fromCalendar: Boolean = false,
    /** Set by the week: this meal comes from an every-week repeat. */
    val repeats: Boolean = false,
) {
    /** What the meal is called on screen: "Pasta", "Leftovers (Pasta)", "Takeaway". */
    val title: String get() = when (kind) {
        Kind.DISH -> dish
        Kind.LEFTOVERS -> if (leftoversOf.isNotEmpty()) "Leftovers ($leftoversOf)" else "Leftovers"
        else -> if (dish.isNotEmpty() && dish != kind.label) "${kind.label} · $dish" else kind.label
    }
    val icon: String get() = if (kind == Kind.DISH) emoji else kind.emoji

    /** The items on the plate: "Rice, sambar, rasam" is three. A meal typed as one dish is a plate of one. */
    val items: List<String> get() = dish.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    /** "Rice, sambar +3": the first two items and how many more, for small spaces. */
    val short: String get() = when {
        kind != Kind.DISH || items.size <= 2 -> title
        else -> items.take(2).joinToString(", ") + " +${items.size - 2}"
    }
}

/** A meal set for one day ([date]) or, with [weekday] (0 = Sunday), for that day every week. */
data class Entry(val slot: Slot, val meal: Meal, val date: LocalDate? = null, val weekday: Int? = null)

/**
 * A dish the household has had: its emoji, how often, whether it was taken off the favourites, and its food groups
 * as the household confirmed them ([groups] null: not asked yet, so the guess from its name is used).
 */
data class Dish(val name: String, val emoji: String, val uses: Int = 0, val hidden: Boolean = false, val groups: Set<FoodGroup>? = null)

object Meals {
    /** Meals on days older than this are forgotten (favourites keep their counts). */
    const val KEEP_DAYS = 56

    private const val PLATE = "\uD83C\uDF7D"

    fun isMealTitle(title: String): Boolean = title.trimStart().startsWith(PLATE)

    /** 0 = Sunday, as the wall. */
    fun weekday(d: LocalDate): Int = (d.dayOfWeek.ordinal + 1) % 7

    /** The first day of the week holding [d]: Monday, or Sunday when [mondayFirst] is off. */
    fun weekStart(d: LocalDate, mondayFirst: Boolean): LocalDate {
        val back = if (mondayFirst) (weekday(d) + 6) % 7 else weekday(d)
        return d.minus(DatePeriod(days = back))
    }

    private val EMOJI = listOf(
        "pizza" to "🍕", "pasta" to "🍝", "spaghetti" to "🍝", "lasagn" to "🍝", "noodle" to "🍜", "ramen" to "🍜", "soup" to "🍲",
        "sambar" to "🍲", "rasam" to "🍲", "stew" to "🍲", "dal" to "🍲", "curry" to "🍛", "masala" to "🥘", "paneer" to "🥘",
        "biryani" to "🍛", "rajma" to "🍛", "chole" to "🍛", "pulao" to "🍚", "rice" to "🍚", "idli" to "🍚", "dosa" to "🥞",
        "pancake" to "🥞", "waffle" to "🧇", "egg" to "🍳", "omelette" to "🍳", "toast" to "🍞", "bread" to "🍞", "sandwich" to "🥪",
        "burger" to "🍔", "taco" to "🌮", "burrito" to "🌯", "wrap" to "🌯", "salad" to "🥗", "poha" to "🥣", "upma" to "🥣",
        "oat" to "🥣", "cereal" to "🥣", "porridge" to "🥣", "muesli" to "🥣", "fish" to "🐟", "chicken" to "🍗", "roast" to "🍗",
        "sushi" to "🍣", "dumpling" to "🥟", "momo" to "🥟", "fries" to "🍟", "paratha" to "🫓", "roti" to "🫓", "chapati" to "🫓",
        "fruit" to "🍎", "yogurt" to "🥣", "cake" to "🍰",
    )

    /** An emoji for a dish from its name; a plate when nothing matches. */
    fun emojiFor(dish: String): String {
        val n = dish.lowercase()
        return EMOJI.firstOrNull { n.contains(it.first) }?.second ?: PLATE
    }

    private val SLOT_PREFIX = Regex("^(breakfast|lunch|dinner|supper|snacks?)\\s*[:\\-–]\\s*", RegexOption.IGNORE_CASE)
    private val IS_OUT = Regex("^\\s*(.+?)\\s+(is|are)\\s+(out|away)\\b", RegexOption.IGNORE_CASE)

    /**
     * A 🍽 calendar event as a meal: the slot from "Breakfast:", "Lunch:", "Dinner:" or "Snacks:", else from a timed
     * event's hour (before 11 breakfast, before 4 pm lunch, else dinner), else dinner. "Sam is out" lines in the
     * description mark people out (any of [names]); the first other line is the note.
     */
    fun fromEvent(e: Event, names: List<String>, clock: WallClock): Pair<LocalDate, Pair<Slot, Meal>>? {
        if (!isMealTitle(e.title)) return null
        var rest = e.title.trimStart().removePrefix(PLATE).removePrefix("\uFE0F").trim()
        val m = SLOT_PREFIX.find(rest)
        val slot = when {
            m != null -> when (m.groupValues[1].lowercase()) {
                "breakfast" -> Slot.BREAKFAST; "lunch" -> Slot.LUNCH; "dinner", "supper" -> Slot.DINNER; else -> Slot.SNACKS
            }
            e.allDay -> Slot.DINNER
            else -> clock.parts(e.start).hour.let { h -> if (h < 11) Slot.BREAKFAST else if (h < 16) Slot.LUNCH else Slot.DINNER }
        }
        if (m != null) rest = rest.substring(m.value.length).trim()
        if (rest.isEmpty()) return null
        val out = HashSet<String>()
        var note = ""
        for (line in e.desc.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            val o = IS_OUT.find(line)
            val who = o?.groupValues?.get(1)?.split(Regex("\\s*(,|and|&)\\s*"))?.mapNotNull { n -> names.firstOrNull { it.equals(n.trim(), true) } }
            if (!who.isNullOrEmpty()) out += who else if (note.isEmpty()) note = line.take(80)
        }
        val kind = when (rest.lowercase()) { "leftovers" -> Kind.LEFTOVERS; "takeaway", "takeout" -> Kind.TAKEAWAY; "eating out", "out" -> Kind.OUT; else -> Kind.DISH }
        return clock.parts(e.start).date to (slot to Meal(rest.take(60), kind = kind, out = out, note = note, fromCalendar = true))
    }

    /**
     * The week from [start] (7 days): for each day and slot, the meal set for that day, else a 🍽 event that day,
     * else an every-week repeat. [events] are the calendar's events (only 🍽 ones are used).
     */
    fun week(start: LocalDate, entries: List<Entry>, events: List<Event>, names: List<String>, clock: WallClock): List<Map<Slot, Meal>> {
        val cal = HashMap<Pair<LocalDate, Slot>, Meal>()
        for (e in events) fromEvent(e, names, clock)?.let { (d, sm) -> cal.putIfAbsent(d to sm.first, sm.second) }
        return (0 until 7).map { i ->
            val d = start.plus(DatePeriod(days = i))
            Slot.entries.mapNotNull { slot -> mealOn(d, slot, entries, cal)?.let { slot to it } }.toMap()
        }
    }

    private fun mealOn(d: LocalDate, slot: Slot, entries: List<Entry>, cal: Map<Pair<LocalDate, Slot>, Meal>): Meal? =
        entries.lastOrNull { it.date == d && it.slot == slot }?.meal
            ?: cal[d to slot]
            ?: entries.lastOrNull { it.weekday == weekday(d) && it.slot == slot && it.date == null }?.meal?.copy(repeats = true)

    /**
     * The meal the wall shows at [minute] of the day: breakfast until 10, lunch until 2 pm, dinner until 9 pm, then
     * tomorrow's breakfast ([tomorrow]). When that one isn't planned, the next one today that is; null when none is.
     */
    fun next(minute: Int, today: Map<Slot, Meal>, tomorrow: Map<Slot, Meal>, slots: Set<Slot>): Pair<Slot, Meal>? {
        val order = listOf(Slot.BREAKFAST to 10 * 60, Slot.LUNCH to 14 * 60, Slot.DINNER to 21 * 60).filter { it.first in slots }
        for ((slot, until) in order) {
            if (minute >= until) continue
            today[slot]?.takeIf { it.kind != Kind.NONE }?.let { return slot to it }
        }
        if (minute >= 21 * 60) order.firstOrNull()?.let { (slot, _) -> tomorrow[slot]?.takeIf { it.kind != Kind.NONE }?.let { return slot to it } }
        return null
    }

    /**
     * The dishes, most used first; hidden ones left out. [known] keeps emojis and hidden marks; counts come from
     * [entries]. With [slot], dishes had at that meal come first (dinners for dinner, not breakfasts).
     */
    fun favourites(entries: List<Entry>, known: List<Dish>, slot: Slot? = null): List<Dish> {
        val inSlot = if (slot == null) emptyMap() else entries.filter { it.slot == slot && it.meal.kind == Kind.DISH }.flatMap { it.meal.items }.groupingBy { it.lowercase() }.eachCount()
        val counts = entries.filter { it.meal.kind == Kind.DISH }.flatMap { it.meal.items }.groupingBy { it.lowercase() }.eachCount()
        val byName = LinkedHashMap<String, Dish>()
        for (d in known) byName[d.name.lowercase()] = d
        for (e in entries) if (e.meal.kind == Kind.DISH) for (item in e.meal.items) {
            byName.getOrPut(item.lowercase()) { Dish(item.replaceFirstChar { it.uppercase() }, emojiFor(item)) }
        }
        return byName.values.map { it.copy(uses = counts[it.name.lowercase()] ?: 0) }.filterNot { it.hidden }
            .sortedWith(compareByDescending<Dish> { inSlot[it.name.lowercase()] ?: 0 }.thenByDescending { it.uses }.thenBy { it.name.lowercase() })
    }

    /** Last week's meals copied into this week's empty ones (only meals set for a day; repeats fill themselves). */
    fun copyLastWeek(start: LocalDate, entries: List<Entry>, slots: Set<Slot>): List<Entry> {
        val out = ArrayList<Entry>()
        for (i in 0 until 7) {
            val d = start.plus(DatePeriod(days = i))
            val before = d.minus(DatePeriod(days = 7))
            for (slot in slots) {
                if (entries.any { it.date == d && it.slot == slot }) continue
                if (entries.any { it.weekday == weekday(d) && it.slot == slot && it.date == null }) continue
                entries.lastOrNull { it.date == before && it.slot == slot }?.let { out += Entry(slot, it.meal.copy(fromCalendar = false), date = d) }
            }
        }
        return out
    }

    /**
     * Dishes for the empty meals of the week from [start] (only [slots], only days from [today]), from [favourites]:
     * a dish already used in that slot first, no dish twice within 4 days, and not what that day had last week.
     * [seed] changes the picks (Shuffle). With [lean] (the week's light food groups), candidates whose [groups] have
     * one of them come first. Returns the suggestions; nothing is saved.
     */
    fun fillGaps(
        start: LocalDate, today: LocalDate, week: List<Map<Slot, Meal>>, lastWeek: List<Map<Slot, Meal>>,
        entries: List<Entry>, favourites: List<Dish>, slots: Set<Slot>, seed: Int = 0,
        lean: Set<FoodGroup> = emptySet(), groups: (String) -> Set<FoodGroup> = { emptySet() },
    ): Map<Pair<Int, Slot>, Dish> {
        if (favourites.isEmpty()) return emptyMap()
        val used = HashMap<Int, MutableSet<String>>()                                    // day → dishes that day
        week.forEachIndexed { i, m -> used[i] = m.values.filter { it.kind == Kind.DISH }.map { it.dish.lowercase() }.toMutableSet() }
        val bySlot = entries.filter { it.meal.kind == Kind.DISH }.groupBy({ it.slot }, { it.meal.dish.lowercase() })
        val out = LinkedHashMap<Pair<Int, Slot>, Dish>()
        for (i in 0 until 7) {
            val d = start.plus(DatePeriod(days = i))
            if (d < today) continue
            for (slot in Slot.entries.filter { it in slots }) {
                if (week[i][slot] != null) continue
                val near = (maxOf(0, i - 3)..minOf(6, i + 3)).flatMap { used[it].orEmpty() }.toSet()
                val last = lastWeek.getOrNull(i)?.get(slot)?.dish?.lowercase()
                val known = bySlot[slot].orEmpty().toSet()
                val pool = favourites.filter { it.name.lowercase() !in near && it.name.lowercase() != last }
                val fits = pool.filter { it.name.lowercase() in known }.ifEmpty { if (slot == Slot.BREAKFAST) emptyList() else pool }
                // Leaning: the ones with what the week is short of, when there are any.
                val ranked = if (lean.isEmpty()) fits else fits.filter { groups(it.name).any { g -> g in lean } }.ifEmpty { fits }
                if (ranked.isEmpty()) continue
                val pick = ranked[(seed + i * 3 + slot.ordinal) .mod(minOf(ranked.size, 4))]   // among the 4 best, turned by the seed
                out[i to slot] = pick
                used.getOrPut(i) { mutableSetOf() } += pick.name.lowercase()
            }
        }
        return out
    }

    /**
     * The plates the household has had ("Rice, sambar, rasam"), most used first and then the latest, as candidates
     * for Fill the gaps and the picker's "Plates you've had".
     */
    fun plates(entries: List<Entry>): List<Dish> =
        entries.filter { it.meal.kind == Kind.DISH && it.meal.items.isNotEmpty() }
            .groupBy { it.meal.items.joinToString(", ").lowercase() }
            .map { (_, list) -> val m = list.last().meal; Triple(Dish(m.items.joinToString(", "), m.emoji, list.size), list.mapNotNull { it.date }.maxOrNull(), m) }
            .sortedWith(compareByDescending<Triple<Dish, LocalDate?, Meal>> { it.first.uses }.thenByDescending { it.second }.thenBy { it.first.name.lowercase() })
            .map { it.first }

    /** [entries] without days older than [KEEP_DAYS] before [today]; every-week repeats stay. */
    fun prune(entries: List<Entry>, today: LocalDate): List<Entry> =
        entries.filter { e -> e.date == null || e.date.daysUntil(today) <= KEEP_DAYS }
}
