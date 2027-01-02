package com.madroid.clockwall

import com.madroid.clockwall.meals.Balance
import com.madroid.clockwall.meals.Cuisine
import com.madroid.clockwall.meals.Dish
import com.madroid.clockwall.meals.Entry
import com.madroid.clockwall.meals.Food
import com.madroid.clockwall.meals.FoodGroup
import com.madroid.clockwall.meals.FoodGroup.DAL
import com.madroid.clockwall.meals.FoodGroup.EGG
import com.madroid.clockwall.meals.FoodGroup.FRUIT
import com.madroid.clockwall.meals.FoodGroup.GRAIN
import com.madroid.clockwall.meals.FoodGroup.GREEN
import com.madroid.clockwall.meals.FoodGroup.MILK
import com.madroid.clockwall.meals.FoodGroup.MILLET
import com.madroid.clockwall.meals.FoodGroup.NUT
import com.madroid.clockwall.meals.FoodGroup.VEG
import com.madroid.clockwall.meals.Kind
import com.madroid.clockwall.meals.Meal
import com.madroid.clockwall.meals.Meals
import com.madroid.clockwall.meals.Part
import com.madroid.clockwall.meals.Slot
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Food balance: groups guessed from South Indian (and other) dish names, plates, the week's balance. Made-up meals. */
class FoodTest {
    private fun g(name: String) = Food.guess(name).first
    private fun part(name: String) = Food.guess(name).second

    @Test fun southIndianNamesGuessTheirGroups() {
        assertEquals(setOf(DAL, VEG), g("Murungakkai sambar"))
        assertEquals(setOf(GREEN, DAL, VEG), g("Keerai kootu"))
        assertEquals(setOf(MILLET), g("Ragi mudde"))
        assertEquals(setOf(GRAIN, MILK), g("Curd rice"))
        assertEquals(setOf(VEG), g("Beans poriyal"))
        assertEquals(setOf(VEG, NUT), g("Cabbage thoran"))
        assertEquals(setOf(MILK, VEG), g("Mor kuzhambu"))
        assertEquals(setOf(DAL), g("Pesarattu"))
        assertEquals(setOf(DAL, VEG), g("Kosambari"))
        assertEquals(setOf(FRUIT), g("Banana"))
        assertEquals(setOf(EGG), g("Boiled egg"))
        assertEquals(setOf(GREEN), g("Thotakura vepudu") - VEG)
        assertEquals(emptySet(), g("Grandma's special"))
    }

    @Test fun itemsGoWhereTheyBelongOnThePlate() {
        assertEquals(Part.BASE, part("Rice"))
        assertEquals(Part.BASE, part("Curd rice"))
        assertEquals(Part.GRAVY, part("Sambar"))
        assertEquals(Part.GRAVY, part("Keerai kootu"))
        assertEquals(Part.VEG, part("Beans poriyal"))
        assertEquals(Part.SIDE, part("Curd"))
        assertEquals(Part.SIDE, part("Coconut chutney"))
        assertEquals(Part.GRAVY, part("Palak dal"))
        assertEquals(Part.GRAVY, part("Tomato rasam"))
        assertEquals(Part.SIDE, part("Kosambari"))            // not sambar
        assertEquals(setOf(GREEN), g("Moringa") )             // not mor (buttermilk)
        assertEquals(setOf(EGG), g("Eggs"))
        Food.starters(Cuisine.SOUTH).forEach { assertTrue(g(it).isNotEmpty(), "$it has no groups") }
        Food.starters(Cuisine.NORTH).forEach { assertTrue(g(it).isNotEmpty(), "$it has no groups") }
        Food.starters(Cuisine.GENERAL).forEach { assertTrue(g(it).isNotEmpty(), "$it has no groups") }
    }

    @Test fun cuisineFollowsTheLocation() {
        assertEquals(Cuisine.SOUTH, Cuisine.fromLocation(12.97, 77.59))   // Bengaluru
        assertEquals(Cuisine.SOUTH, Cuisine.fromLocation(13.08, 80.27))   // Chennai
        assertEquals(Cuisine.SOUTH, Cuisine.fromLocation(9.93, 76.26))    // Kochi
        assertEquals(Cuisine.SOUTH, Cuisine.fromLocation(17.39, 78.49))   // Hyderabad
        assertEquals(Cuisine.NORTH, Cuisine.fromLocation(28.61, 77.21))   // Delhi
        assertEquals(Cuisine.GENERAL, Cuisine.fromLocation(51.5, -0.12))
        assertEquals(Cuisine.GENERAL, Cuisine.fromLocation(null, null))
    }

    @Test fun aPlateIsItsItemsTogether() {
        val lunch = Meal("Rice, sambar, rasam, beans poriyal, curd")
        assertEquals(5, lunch.items.size)
        assertEquals("Rice, sambar +3", lunch.short)
        assertEquals(setOf(GRAIN, DAL, VEG, MILK), Food.groupsOf(lunch, emptyList()))
        // The household's answer beats the guess
        assertEquals(setOf(GRAIN, VEG, MILK, GREEN), Food.groupsOf(lunch, listOf(Dish("Sambar", "🍲", groups = setOf(GREEN)), Dish("Rasam", "🍲", groups = emptySet()))))
        assertEquals(setOf(GRAIN, DAL, VEG), Food.groupsOf(Meal("", kind = Kind.LEFTOVERS, leftoversOf = "Bisi bele bath"), emptyList()))
        assertEquals(emptySet(), Food.groupsOf(Meal("", kind = Kind.TAKEAWAY), emptyList()))
        // Favourites count items, not plates
        val fav = Meals.favourites(listOf(Entry(Slot.LUNCH, lunch, LocalDate(2026, 3, 2)), Entry(Slot.LUNCH, Meal("Rice, rasam"), LocalDate(2026, 3, 3))), emptyList())
        assertEquals(listOf("Rasam" to 2, "Rice" to 2), fav.take(2).map { it.name to it.uses })
    }

    @Test fun theWeeksBalanceSaysWhatsLight() {
        val week = listOf(
            mapOf(Slot.BREAKFAST to Meal("Idli, sambar"), Slot.LUNCH to Meal("Rice, sambar, beans poriyal, curd"), Slot.DINNER to Meal("Chapati, kurma")),
            mapOf(Slot.BREAKFAST to Meal("Ragi dosa, coconut chutney"), Slot.LUNCH to Meal("Curd rice, banana")),
            mapOf(Slot.LUNCH to Meal("Rice, keerai kootu, curd"), Slot.DINNER to Meal("", kind = Kind.TAKEAWAY)),
            emptyMap(), emptyMap(), emptyMap(), emptyMap(),
        )
        val b = Balance.of(week, emptyList())
        assertEquals(6, b.meals)                 // takeaway doesn't count
        assertEquals(3, b.days)
        assertEquals(4, b.protein)               // idli & sambar, rice & sambar, ragi dosa (dosa batter has dal), kootu
        assertEquals(1, b.greenDays)
        assertEquals(1, b.fruit)
        assertEquals(1, b.millet)
        assertEquals(3, b.milkDays)
        assertEquals(2, b.vegDays)               // the ragi dosa and curd rice day had none
        assertEquals(setOf(GREEN, VEG, FRUIT), b.light)
        assertTrue(Balance.of(List(7) { emptyMap() }, emptyList()).let { it.isEmpty && it.light.isEmpty() })
    }

    @Test fun fillTheGapsLeansTowardsWhatsLight() {
        val plates = listOf("Rice, sambar, beans poriyal", "Rice, keerai kootu, curd", "Lemon rice, curd", "Rice, rasam, cabbage thoran")
        val entries = plates.map { Entry(Slot.LUNCH, Meal(it), LocalDate(2026, 2, 1)) }
        val cand = Meals.plates(entries)
        val empty = List(7) { emptyMap<Slot, Meal>() }
        val mon = LocalDate(2026, 3, 2)
        for (seed in 0 until 4) {
            val got = Meals.fillGaps(mon, mon, empty, empty, entries, cand, setOf(Slot.LUNCH), seed, setOf(GREEN)) { Food.groupsOf(Meal(it), emptyList()) }
            assertEquals("Rice, keerai kootu, curd", got[0 to Slot.LUNCH]!!.name)
            // Never twice within 4 days, so the other days get the rest
            assertTrue((1..3).none { got[it to Slot.LUNCH]?.name == "Rice, keerai kootu, curd" })
        }
    }
}
