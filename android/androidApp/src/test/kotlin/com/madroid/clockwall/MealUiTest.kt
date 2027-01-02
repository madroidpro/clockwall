package com.madroid.clockwall

import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.madroid.clockwall.data.InMemoryMealStore
import com.madroid.clockwall.data.MealData
import com.madroid.clockwall.data.MealJson
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.meals.Dish
import com.madroid.clockwall.meals.Entry
import com.madroid.clockwall.meals.Kind
import com.madroid.clockwall.meals.Meal
import com.madroid.clockwall.meals.Slot
import com.madroid.clockwall.model.Event
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.meals.MealTags
import com.madroid.clockwall.ui.overlays.Overlay
import com.madroid.clockwall.ui.settings.Section
import com.madroid.clockwall.ui.settings.SettingsCallbacks
import com.madroid.clockwall.ui.settings.SettingsScreen
import com.madroid.clockwall.ui.wall.Tags
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A 🍽 event in the family calendar: Saturday's dinner, with Sam out. Made up. */
private val PLATE_EVENT = Event("🍽 Dinner: Idiyappam, veg stew", Demo.at(0, 0) + 86_400_000L, Demo.at(0, 0) + 2 * 86_400_000L, true, desc = "Sam is out\nMake extra for Sunday lunch")

private fun mealState(hour: Int, minute: Int, layout: Layout = Layout.A, data: MealData = Demo.mealData(), settings: (WallSettings) -> WallSettings = { it }) =
    Demo.state(
        Demo.at(hour, minute), layout, people = true, meals = data, extraEvents = listOf(PLATE_EVENT),
        settings = settings(WallSettings(layout = layout, location = com.madroid.clockwall.model.Location(12.9716, 77.5946, "Bengaluru"))),
    )

/** The meal plan in the wall's state, and its store. */
class MealStateTest {
    @Test fun theWallShowsTheNextMeal() {
        assertEquals("BREAKFAST Upma, coconut chutney", mealState(7, 30).meals.next.let { "${it!!.first} ${it.second.dish}" })
        assertEquals("Lemon rice, curd", mealState(12, 0).meals.next!!.second.dish)
        assertEquals("Dosa, coconut chutney", mealState(17, 40).meals.next!!.second.dish)
        assertTrue(mealState(17, 40).meals.next!!.second.repeats)
        // After 9 pm: tomorrow's breakfast
        val late = mealState(21, 30)
        assertEquals("Masala dosa, sambar", late.meals.next!!.second.dish)
        assertTrue(late.meals.nextIsTomorrow)
        assertNull(mealState(17, 40) { it.copy(mealsOnWall = false) }.meals.next)
        assertNull(mealState(17, 40, data = MealData()).meals.next)
    }

    @Test fun plateEventsLeaveTheEventList() {
        val s = mealState(17, 40)
        assertTrue(s.week.upcoming.none { it.title.startsWith("🍽") })
        assertEquals(1, s.meals.events.size)
        val off = mealState(17, 40) { it.copy(mealsFromCalendar = false) }
        assertTrue(off.week.upcoming.any { it.title.startsWith("🍽") })
    }

    @Test fun theStoreRemembersDishesAndRepeats() = runBlocking {
        val today = LocalDate(2026, 3, 6)
        val store = InMemoryMealStore()
        store.set(Slot.DINNER, Meal("Tacos"), today, null, today)
        store.set(Slot.DINNER, Meal("Pizza night"), today, 5, today)        // every Friday; the day's Tacos go
        store.set(Slot.LUNCH, Meal("", kind = Kind.TAKEAWAY), today, null, today)
        val d = store.current()
        assertEquals(listOf("LUNCH takeaway null", "DINNER Pizza night 5"), d.entries.map { "${it.slot} ${it.meal.dish.ifEmpty { it.meal.kind.key }} ${it.weekday}" }.sorted().reversed())
        assertEquals(listOf("Tacos", "Pizza night"), d.dishes.map { it.name })
        // A plate's items are remembered one by one
        store.set(Slot.LUNCH, Meal("Rice, sambar, curd"), today, null, today)
        assertEquals(listOf("Tacos", "Pizza night", "Rice", "Sambar", "Curd"), store.current().dishes.map { it.name })
        // Renaming a favourite renames it in the plan; hiding keeps the plan
        store.saveDish("Pizza night", Dish("Pizza", "🍕"))
        store.saveDish("Tacos", Dish("Tacos", "🌮", hidden = true))
        val e = store.current()
        assertTrue(e.entries.any { it.meal.dish == "Pizza" })
        assertEquals(listOf("Curd", "Pizza", "Rice", "Sambar"), com.madroid.clockwall.meals.Meals.favourites(e.entries, e.dishes).map { it.name })
    }

    @Test fun jsonRoundTripsAndSkipsJunk() {
        val d = Demo.mealData().let { it.copy(dishes = listOf(Dish("Tacos", "🌮", hidden = true), Dish("Vendakkai fry", "🍽", groups = setOf(com.madroid.clockwall.meals.FoodGroup.VEG)), Dish("Murukku", "🍽", groups = emptySet()))) }
        val back = MealJson.parse(MealJson.format(d))
        assertEquals(d.entries.map { it.copy(meal = it.meal.copy(repeats = false)) }, back.entries)
        assertEquals(d.dishes, back.dishes)
        assertEquals(MealData(), MealJson.parse("not json"))
        assertEquals(1, MealJson.parse("""{"entries":[{"slot":"dinner","meal":{"dish":"Pasta"},"date":"2026-03-06"},{"slot":"x"},{"slot":"lunch","meal":{"dish":"A"}}]}""").entries.size)
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
class MealScreens {
    @get:Rule val compose = createComposeRule()

    private val set = mutableListOf<String>()
    private val added = mutableListOf<Entry>()
    private val dishes = mutableListOf<Dish>()
    private var guarded = 0

    private val callbacks = object : WallCallbacks {
        override fun openSettings() {}
        override fun syncNow() {}
        override fun toggleTodo(key: String) {}
        override fun guardEdit(then: () -> Unit) { guarded++; then() }
        override fun setMeal(slot: Slot, meal: Meal?, date: LocalDate?, weekday: Int?) {
            set += "$slot ${meal?.let { listOf(it.title, it.out.sorted().joinToString("+")).filter { t -> t.isNotEmpty() }.joinToString(" / ") }} $date $weekday"
        }
        override fun addMeals(entries: List<Entry>) { added += entries }
        override fun saveDish(old: String?, dish: Dish) { dishes += dish }
    }

    private fun show(s: WallState, overlay: Overlay? = null) {
        compose.mainClock.autoAdvance = false
        compose.setContent { WallScreen(s, null, false, callbacks, initialOverlay = overlay) }
        compose.mainClock.advanceTimeBy(3_000)
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
    }

    private fun shoot(name: String) = compose.onRoot().captureRoboImage("build/outputs/roborazzi/meals/$name.png")

    @Test fun wallCardInTheStrip() {
        show(mealState(17, 40))
        shoot("wall-A")
        compose.onNodeWithText("Dinner tonight", useUnmergedTree = true).assertExists()
        tap(MealTags.CARD)
        compose.onNodeWithTag(MealTags.PAGE, useUnmergedTree = true).assertExists()
    }

    /** Layouts without a strip use the free chip spot, clear of the clock, date, weather and panels. */
    private fun chipSpot(l: Layout) {
        show(mealState(17, 40, l))
        val chip = compose.onNodeWithTag(MealTags.CARD, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().size
        listOf(Tags.TIME, Tags.DATE, Tags.WEATHER, Tags.PANEL).forEach { tag ->
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().forEach {
                assertTrue("$l: the meal card covers the $tag", !chip.overlaps(it.boundsInRoot))
            }
        }
        assertTrue("$l: on screen", chip.left >= 0 && chip.top >= 0 && chip.right <= root.width && chip.bottom <= root.height)
        shoot("wall-${l.letter.uppercase()}")
    }

    @Test fun groupsOffLooksAsBefore() {
        show(mealState(17, 40) { it.copy(mealGroups = false) }, Overlay.MEALS)
        assertEquals(0, compose.onAllNodesWithTag(MealTags.BALANCE, useUnmergedTree = true).fetchSemanticsNodes().size)
        shoot("week-no-groups")
    }

    @Test fun wallB() = chipSpot(Layout.B)
    @Test fun wallC() = chipSpot(Layout.C)
    @Test fun wallD() = chipSpot(Layout.D)
    @Test fun wallE() = chipSpot(Layout.E)
    @Test fun wallG() = chipSpot(Layout.G)

    @Test fun tapBarOpensTheWeek() {
        show(mealState(17, 40))
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.6f, height * 0.33f)) }
        compose.waitForIdle()
        repeat(5) { compose.mainClock.advanceTimeBy(100) }
        tap(MealTags.BUTTON)
        compose.onNodeWithTag(MealTags.PAGE, useUnmergedTree = true).assertExists()
    }

    @Test fun theWeek() {
        show(mealState(17, 40), Overlay.MEALS)
        shoot("week")
        // The 🍽 event fills Saturday dinner, with Sam out
        compose.onNodeWithText("Idiyappam, veg stew", useUnmergedTree = true).assertExists()
        assertEquals(1, compose.onAllNodesWithText("🗓 from Calendar", useUnmergedTree = true).fetchSemanticsNodes().size)
        // The balance: greens only on Wednesday
        compose.onNodeWithTag(MealTags.BALANCE, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Greens on 1 day", useUnmergedTree = true).assertExists()
        tap(MealTags.NEXT)
        shoot("week-next")
    }

    @Test fun buildAPlate() {
        show(mealState(17, 40), Overlay.MEALS)
        tap(MealTags.cell(6, Slot.LUNCH))                   // Sunday lunch, empty
        compose.onNodeWithTag(MealTags.PICKER, useUnmergedTree = true).assertExists()
        shoot("pick")
        tap(MealTags.fav("Rice"))
        tap(MealTags.fav("Sambar"))
        tap(MealTags.fav("Beans poriyal"))
        tap(MealTags.fav("Curd"))
        tap(MealTags.eater("Sam"))
        shoot("pick-plate")
        compose.onNodeWithText("Add greens?", substring = true, useUnmergedTree = true).assertExists()
        tap(MealTags.SAVE)
        assertEquals(listOf("LUNCH Rice, Sambar, Beans poriyal, Curd / Sam 2026-03-08 null"), set)
        compose.onNodeWithTag(MealTags.PAGE, useUnmergedTree = true).assertExists()   // all known: nothing to confirm
    }

    @Test fun aPlateYouveHadInOneTap() {
        show(mealState(17, 40), Overlay.MEALS)
        tap(MealTags.cell(5, Slot.LUNCH))
        shoot("pick-plates")
        tap(MealTags.plate("Rice, keerai kootu, curd"))     // the latest plates come first
        tap(MealTags.SAVE)
        assertEquals("LUNCH Rice, keerai kootu, curd 2026-03-07 null", set.single())
    }

    @Test fun leftoversAndANewDish() {
        show(mealState(17, 40), Overlay.MEALS)
        tap(MealTags.cell(5, Slot.LUNCH))                   // Saturday lunch: leftovers of Friday's dinner
        tap(MealTags.quick(Kind.LEFTOVERS))
        shoot("pick-leftovers")
        tap(MealTags.SAVE)
        tap(MealTags.cell(6, Slot.DINNER))                  // Sunday dinner: chapati and a new dish, every week
        tap(MealTags.fav("Chapati"))
        compose.onNodeWithTag(MealTags.FIELD, useUnmergedTree = true).performTextInput("Vendakkai fry")
        compose.waitForIdle()
        tap(MealTags.REPEAT)
        shoot("pick-typed")
        tap(MealTags.SAVE)
        assertEquals("LUNCH Leftovers (Dosa, coconut chutney) 2026-03-07 null", set[0])
        assertEquals("DINNER Chapati, Vendakkai fry 2026-03-08 0", set[1])
        // The new dish: its groups, guessed from the name, asked once
        compose.onNodeWithTag(MealTags.DISH, useUnmergedTree = true).assertExists()
        shoot("new-dish")
        tap("meal-group-nut")                               // say it has peanuts
        tap(MealTags.DISH_OK)
        assertEquals(listOf(Dish("Vendakkai fry", "🍽", groups = setOf(com.madroid.clockwall.meals.FoodGroup.VEG, com.madroid.clockwall.meals.FoodGroup.NUT))).map { it.name to it.groups }, dishes.map { it.name to it.groups })
        compose.onNodeWithTag(MealTags.PAGE, useUnmergedTree = true).assertExists()
    }

    @Test fun fillTheGaps() {
        show(mealState(17, 40), Overlay.MEALS)
        tap(MealTags.FILL)
        shoot("fill")
        compose.onNodeWithText("leaning towards greens", substring = true, useUnmergedTree = true).assertExists()
        assertTrue(compose.onAllNodesWithText("adds greens", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        tap(MealTags.SHUFFLE)
        shoot("fill-shuffled")
        tap(MealTags.USE)
        // Only today and later: Fri, Sat and Sun's empty meals (Saturday dinner is the calendar's)
        assertTrue(added.isNotEmpty())
        assertTrue(added.all { it.date!! >= LocalDate(2026, 3, 6) })
        assertTrue(added.none { it.slot == Slot.DINNER && it.date == LocalDate(2026, 3, 7) })
        assertEquals(added.size, added.map { it.slot to it.date }.toSet().size)
    }

    @Test fun kioskCanAskForThePin() {
        show(mealState(17, 40) { it.copy(mealsKioskEdit = false) }, Overlay.MEALS)
        tap(MealTags.cell(3, Slot.DINNER))
        assertEquals(1, guarded)
    }

    @Test fun settingsMeals() {
        val s = mealState(17, 40)
        compose.setContent {
            SettingsScreen(s, false, object : SettingsCallbacks {
                override fun back() {}
                override fun update(change: (WallSettings) -> WallSettings) {}
                override fun setCalendarUrl(url: String?) {}
                override fun syncNow() {}
                override fun previewNight() {}
                override fun pickPhotoFolder() {}
                override fun openLicenses() {}
                override fun scanQr() {}
                override fun chooseMode(to: com.madroid.clockwall.data.DisplayMode) {}
                override fun openHomeSettings() {}
                override fun openScreenSaverSettings() {}
                override fun leaveKiosk() {}
                override fun changePin() {}
                override fun lockNow() {}
            }, initial = Section.MEALS)
        }
        shoot("settings")
    }
}
