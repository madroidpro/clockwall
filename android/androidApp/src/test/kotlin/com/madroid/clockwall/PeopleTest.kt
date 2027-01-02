package com.madroid.clockwall

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.overlays.Overlay
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import com.madroid.clockwall.data.PersonEntry
import com.madroid.clockwall.data.SettingsStore
import com.madroid.clockwall.ui.settings.Section
import com.madroid.clockwall.ui.settings.SettingsCallbacks
import com.madroid.clockwall.ui.settings.SettingsScreen
import com.madroid.clockwall.ui.settings.personDetail
import com.madroid.clockwall.data.WallSettings
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Colour per person: what the demo household's people look like on the wall. */
class PeopleStateTest {
    @Test fun eventsKnowWhoseTheyAre() {
        val s = Demo.state(Demo.at(12, 30), Layout.A, people = true)
        assertEquals(listOf("Alex", "Sam", "Jamie"), s.people.map { it.name })
        val swim = s.week.upcoming.single { it.title == "Swimming" }
        assertEquals(listOf(0, 1), swim.who)                                   // in the family, Alex's and Sam's calendars: shown once
        assertEquals(listOf(1), s.week.upcoming.single { it.title == "Dentist" }.who)
        assertEquals(emptyList<Int>(), s.week.upcoming.single { it.title == "Dinner with the Lees" }.who)
        assertEquals(2, s.people[0].eventsThisWeek)                          // Piano lesson and Swimming
    }

    @Test fun theMonthViewHasTheWholeMonth() {
        val s = Demo.state(Demo.at(12, 30), Layout.A, people = true)
        val mo = com.madroid.clockwall.events.Month.load(s.source!!, 2026, 2, s.clock)
        assertEquals(6, mo.weeks)                                             // 1 March 2026 is a Sunday
        assertEquals(23, s.clock.parts(mo.days[0].start).day)                 // Monday 23 February leads in
        val titles = mo.eventsInMonth().map { it.title }.toSet()
        assertTrue(titles.containsAll(setOf("Book club", "Holi party", "Cricket match", "Piano recital")))
        val cousins = mo.days.filter { d -> d.events.any { it.title == "Cousins visiting" } }.map { s.clock.parts(it.start).day }
        assertEquals(listOf(14, 15), cousins)                                 // on each day it covers
        assertEquals(listOf(1), mo.days.single { s.clock.parts(it.start).day == 21 && it.inMonth }.events.single { it.title == "Cricket match" }.who)
        assertEquals(1, mo.eventsInMonth { 1 in it.who }.count { it.title == "Cricket match" })
    }

    @Test fun peopleAreStoredAndBadEntriesDropped() {
        val ppl = listOf(PersonEntry("a1", "Alex", 0), PersonEntry("s2", "Sam \"Jr\"", 4))
        assertEquals(ppl, SettingsStore.parsePeople(SettingsStore.formatPeople(ppl)))
        val bad = """[{"id":"../x","name":"A","color":1},{"id":"ok","name":"  ","color":1},{"id":"ok2","name":"Jamie","color":99},{"id":"ok2","name":"Dup","color":1}]"""
        assertEquals(listOf(PersonEntry("ok2", "Jamie", 0)), SettingsStore.parsePeople(bad))
        assertEquals(emptyList<PersonEntry>(), SettingsStore.parsePeople("not json"))
    }

    @Test fun aSetupCodeKeepsColoursOfPeopleAlreadyHere() {
        val before = listOf(PersonEntry("a1", "Alex", 5), PersonEntry("r9", "Robin", 0), PersonEntry("s2", "Sam", 1))
        var n = 0
        val after = SettingsStore.peopleFromSetup(before, listOf("Jamie", "alex", "Sam"), { "new${++n}" })
        // Alex and Sam keep id and colour (Alex takes the code's spelling), Jamie gets the first free colour
        // (coral, as Robin is leaving), Robin is gone.
        assertEquals(listOf(PersonEntry("new1", "Jamie", 0), PersonEntry("a1", "alex", 5), PersonEntry("s2", "Sam", 1)), after)
    }

    @Test fun settingsSaysWhenSomeonesCalendarFailed() {
        val s = Demo.state(Demo.at(12, 30), Layout.A, people = true)
        val (ok, bad1) = personDetail(s.people[0], listOf("Calendar: updated, 12 events in the file.", "Alex's calendar: updated, 2 events in the file."))
        assertEquals("Coral · own calendar · 2 events this week", ok)
        assertEquals(false, bad1)
        val (msg, bad2) = personDetail(s.people[1], listOf("Sam's calendar: download failed, kept the previous one."))
        assertTrue(msg, bad2)
        val (none, _) = personDetail(s.people[2].copy(hasLink = false), null)
        assertTrue(none, none.contains("no calendar of their own"))
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
class PeopleScreens {
    @get:Rule val compose = createComposeRule()

    private val noCallbacks = object : WallCallbacks {
        override fun openSettings() {}
        override fun syncNow() {}
        override fun toggleTodo(key: String) {}
    }

    private fun shoot(name: String, s: WallState, overlay: Overlay? = null, then: () -> Unit = {}) {
        compose.mainClock.autoAdvance = false
        compose.setContent { WallScreen(s, null, false, noCallbacks, initialOverlay = overlay) }
        compose.mainClock.advanceTimeBy(3_000)
        then()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/people/$name.png")
    }

    private fun layout(l: Layout) = shoot("people-${l.letter.uppercase()}", Demo.state(Demo.at(12, 30), l, people = true))

    @Test fun a() = layout(Layout.A)
    @Test fun b() = layout(Layout.B)
    @Test fun c() = layout(Layout.C)
    @Test fun d() = layout(Layout.D)
    @Test fun e() = layout(Layout.E)
    @Test fun f() = layout(Layout.F)
    @Test fun g() = layout(Layout.G)
    @Test fun h() = layout(Layout.H)
    private fun settings(name: String, then: () -> Unit = {}) {
        val s = Demo.state(Demo.at(12, 30), Layout.A, people = true)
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
            }, initial = Section.CALENDAR)
        }
        then()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/people/$name.png")
    }

    @Test fun settingsPeople() = settings("settings-people") { compose.onNodeWithTag("person-Alex").performScrollTo() }
    @Test fun settingsEdit() = settings("settings-people-edit") {
        compose.onNodeWithTag("person-Sam").performScrollTo()
        compose.onAllNodesWithText("Edit")[1].performClick()
        compose.onNodeWithTag("person-editor").performScrollTo()
    }

    private fun month(name: String, then: () -> Unit = {}) =
        shoot(name, Demo.state(Demo.at(12, 30), Layout.A, people = true), Overlay.WEEK) {
            compose.onNodeWithText("Month").performClick()
            compose.mainClock.advanceTimeBy(500)
            then()
            compose.mainClock.advanceTimeBy(500)
        }

    @Test fun monthView() = month("people-month")
    @Test fun monthPickADay() = month("people-month-day") { compose.onNodeWithTag("day-21-in").performClick() }
    @Test fun monthJustSam() = month("people-month-sam") { compose.onNodeWithText("Sam").performClick() }
    @Test fun monthNext() = month("people-month-april") { compose.onNodeWithText("›").performClick() }

    @Test fun week() = shoot("people-week", Demo.state(Demo.at(12, 30), Layout.A, people = true), Overlay.WEEK)
    @Test fun weekJustSam() = shoot("people-week-sam", Demo.state(Demo.at(12, 30), Layout.A, people = true), Overlay.WEEK) {
        compose.onNodeWithText("Sam").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
    }
}
