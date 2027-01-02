package com.madroid.clockwall

import com.madroid.clockwall.meals.Dish
import com.madroid.clockwall.meals.Entry
import com.madroid.clockwall.meals.Kind
import com.madroid.clockwall.meals.Meal
import com.madroid.clockwall.meals.Meals
import com.madroid.clockwall.meals.Slot
import com.madroid.clockwall.model.Event
import com.madroid.clockwall.model.WallClock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Meal plan: the week, 🍽 calendar events, the wall's next meal and Fill the gaps. Made-up people and dishes only. */
class MealsTest {
    private val clock = WallClock(TimeZoneContext.System.get("Asia/Kolkata"))
    private val names = listOf("Alex", "Sam", "Jamie", "Robin")
    private val mon = LocalDate(2026, 3, 2)
    private val fri = LocalDate(2026, 3, 6)
    private val all = Slot.entries.toSet() - Slot.SNACKS
    private fun day(i: Int) = mon.plus(DatePeriod(days = i))
    private fun ev(title: String, d: Int, allDay: Boolean = true, h: Int = 0, desc: String = "") =
        Event(title, clock.ms(2026, 2, d, h, 0), clock.ms(2026, 2, d, h + 1, 0), allDay, desc)

    @Test fun weeksStartOnMondayOrSunday() {
        assertEquals(mon, Meals.weekStart(fri, true))
        assertEquals(LocalDate(2026, 3, 1), Meals.weekStart(fri, false))
        assertEquals(LocalDate(2026, 3, 8), Meals.weekStart(LocalDate(2026, 3, 8), false))
        assertEquals(mon, Meals.weekStart(LocalDate(2026, 3, 8), true))
        assertEquals(5, Meals.weekday(fri))
    }

    @Test fun plateEventsBecomeMeals() {
        val (d, sm) = Meals.fromEvent(ev("🍽 Dinner: Paneer butter masala", 7, desc = "Sam is out\nMake extra for Sunday lunch"), names, clock)!!
        assertEquals(LocalDate(2026, 3, 7), d)
        assertEquals(Slot.DINNER, sm.first)
        assertEquals("Paneer butter masala", sm.second.dish)
        assertEquals(setOf("Sam"), sm.second.out)
        assertEquals("Make extra for Sunday lunch", sm.second.note)
        assertTrue(sm.second.fromCalendar)
        // No slot word: a timed event goes by its hour, an all-day one is dinner
        assertEquals(Slot.BREAKFAST, Meals.fromEvent(ev("🍽 Pancakes", 7, false, 8), names, clock)!!.second.first)
        assertEquals(Slot.LUNCH, Meals.fromEvent(ev("🍽️ Sandwiches", 7, false, 12), names, clock)!!.second.first)
        assertEquals(Slot.DINNER, Meals.fromEvent(ev("🍽 Tacos", 7), names, clock)!!.second.first)
        assertEquals(Kind.TAKEAWAY, Meals.fromEvent(ev("🍽 Lunch: Takeaway", 7), names, clock)!!.second.second.kind)
        assertNull(Meals.fromEvent(ev("Dinner with the Lees", 7), names, clock))
        assertNull(Meals.fromEvent(ev("🍽 Dinner:", 7), names, clock))
    }

    @Test fun aDayBeatsTheCalendarWhichBeatsARepeat() {
        val pizza = Entry(Slot.DINNER, Meal("Pizza night"), weekday = 5)
        val pasta = Entry(Slot.DINNER, Meal("Pasta"), date = fri)
        val events = listOf(ev("🍽 Dinner: Tacos", 6), ev("🍽 Dinner: Rajma chawal", 13))
        val week = Meals.week(mon, listOf(pizza), events, names, clock)
        assertEquals("Tacos", week[4][Slot.DINNER]!!.dish)
        val mine = Meals.week(mon, listOf(pizza, pasta), events, names, clock)
        assertEquals("Pasta", mine[4][Slot.DINNER]!!.dish)
        val next = Meals.week(LocalDate(2026, 3, 9), listOf(pizza, pasta), events, names, clock)
        assertEquals("Rajma chawal", next[4][Slot.DINNER]!!.dish)
        val later = Meals.week(LocalDate(2026, 3, 16), listOf(pizza, pasta), events, names, clock)
        assertEquals("Pizza night", later[4][Slot.DINNER]!!.dish)
        assertTrue(later[4][Slot.DINNER]!!.repeats)
        assertNull(later[3][Slot.DINNER])
    }

    @Test fun theWallShowsTheNextMeal() {
        val today = mapOf(Slot.BREAKFAST to Meal("Poha"), Slot.LUNCH to Meal("Dal & rice"), Slot.DINNER to Meal("Pizza night"))
        val tomorrow = mapOf(Slot.BREAKFAST to Meal("Pancakes"))
        assertEquals("Poha", Meals.next(7 * 60, today, tomorrow, all)!!.second.dish)
        assertEquals("Dal & rice", Meals.next(10 * 60, today, tomorrow, all)!!.second.dish)
        assertEquals(Slot.DINNER, Meals.next(17 * 60 + 40, today, tomorrow, all)!!.first)
        assertEquals("Pancakes", Meals.next(21 * 60 + 5, today, tomorrow, all)!!.second.dish)
        // No lunch planned: dinner shows from the morning; nothing planned: nothing shows
        assertEquals("Pizza night", Meals.next(11 * 60, today - Slot.LUNCH, tomorrow, all)!!.second.dish)
        assertNull(Meals.next(11 * 60, mapOf(Slot.DINNER to Meal("", kind = Kind.NONE)), emptyMap(), all))
        assertNull(Meals.next(22 * 60, today, emptyMap(), all))
    }

    @Test fun favouritesAreMostUsedFirst() {
        val e = listOf(
            Entry(Slot.DINNER, Meal("Pasta"), date = day(0)), Entry(Slot.DINNER, Meal("pasta"), date = day(1)),
            Entry(Slot.LUNCH, Meal("Dal & rice"), date = day(0)), Entry(Slot.LUNCH, Meal("", kind = Kind.TAKEAWAY), date = day(2)),
        )
        val fav = Meals.favourites(e, listOf(Dish("Tacos", "🌮"), Dish("Noodles", "🍜", hidden = true)))
        assertEquals(listOf("Pasta" to 2, "Dal & rice" to 1, "Tacos" to 0), fav.map { it.name to it.uses })
        assertEquals(listOf("Dal & rice", "Pasta", "Tacos"), Meals.favourites(e, listOf(Dish("Tacos", "🌮")), Slot.LUNCH).map { it.name })
        assertEquals("🍝", Meals.emojiFor("Pasta bake"))
        assertEquals("🍽", Meals.emojiFor("Grandma's special"))
    }

    @Test fun copyLastWeekFillsOnlyEmptyMeals() {
        val last = LocalDate(2026, 2, 23)
        val e = listOf(
            Entry(Slot.DINNER, Meal("Pasta"), date = last), Entry(Slot.DINNER, Meal("Rajma chawal"), date = mon),
            Entry(Slot.LUNCH, Meal("Dal & rice"), date = last.plus(DatePeriod(days = 1))),
            Entry(Slot.DINNER, Meal("Pizza night"), date = last.plus(DatePeriod(days = 4))), Entry(Slot.DINNER, Meal("Pizza night"), weekday = 5),
        )
        val copied = Meals.copyLastWeek(mon, e, all)
        assertEquals(listOf("Tue 3 LUNCH Dal & rice"), copied.map { "Tue ${it.date!!.day} ${it.slot} ${it.meal.dish}" })
    }

    @Test fun fillTheGapsKeepsDishesApart() {
        val fav = listOf("Pasta", "Tacos", "Rajma chawal", "Sambar rice", "Noodles").map { Dish(it, Meals.emojiFor(it)) }
        val entries = fav.map { Entry(Slot.DINNER, Meal(it.name), date = LocalDate(2026, 2, 1)) }
        val week = (0 until 7).map { i -> if (i == 0) mapOf(Slot.DINNER to Meal("Pasta")) else emptyMap() }
        val lastWeek = (0 until 7).map { i -> if (i == 6) mapOf(Slot.DINNER to Meal("Tacos")) else emptyMap<Slot, Meal>() }
        for (seed in 0 until 5) {
            val got = Meals.fillGaps(mon, mon, week, lastWeek, entries, fav, setOf(Slot.DINNER), seed)
            assertEquals((1..6).toList(), got.keys.map { it.first })
            val dinners = listOf("pasta") + (1..6).map { got[it to Slot.DINNER]!!.name.lowercase() }
            for (i in dinners.indices) for (j in i + 1..minOf(i + 3, 6)) assertTrue(dinners[i] != dinners[j], "seed $seed: $dinners")
            assertTrue(got[6 to Slot.DINNER]!!.name != "Tacos")
        }
        // Past days are left alone, and breakfast only gets breakfast dishes
        assertEquals(setOf(4, 5, 6), Meals.fillGaps(mon, fri, week, lastWeek, entries, fav, setOf(Slot.DINNER)).keys.map { it.first }.toSet())
        assertTrue(Meals.fillGaps(mon, mon, week, lastWeek, entries, fav, setOf(Slot.BREAKFAST)).isEmpty())
    }

    @Test fun oldDaysAreForgotten() {
        val e = listOf(Entry(Slot.DINNER, Meal("Pasta"), date = LocalDate(2026, 1, 1)), Entry(Slot.DINNER, Meal("Pizza"), weekday = 5), Entry(Slot.LUNCH, Meal("Dal"), date = fri))
        assertEquals(listOf("Pizza", "Dal"), Meals.prune(e, fri).map { it.meal.dish })
    }
}
