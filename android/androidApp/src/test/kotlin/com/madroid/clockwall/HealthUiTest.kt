package com.madroid.clockwall

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.madroid.clockwall.data.HealthData
import com.madroid.clockwall.data.HealthJson
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.health.DoseStatus
import com.madroid.clockwall.health.Food
import com.madroid.clockwall.health.Mark
import com.madroid.clockwall.health.Medicine
import com.madroid.clockwall.health.Tick
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.health.Draft
import com.madroid.clockwall.ui.health.HealthTags
import com.madroid.clockwall.ui.health.Length
import com.madroid.clockwall.ui.health.WizardTags
import com.madroid.clockwall.ui.health.chipText
import com.madroid.clockwall.ui.health.summary
import com.madroid.clockwall.ui.overlays.Overlay
import com.madroid.clockwall.ui.settings.Section
import com.madroid.clockwall.ui.settings.SettingsCallbacks
import com.madroid.clockwall.ui.settings.SettingsScreen
import com.madroid.clockwall.ui.wall.Tags
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun healthState(hour: Int, minute: Int, layout: Layout = Layout.A, alert: Boolean = false, settings: (WallSettings) -> WallSettings = { it }) =
    Demo.state(
        Demo.at(hour, minute), layout, people = true, health = Demo.healthData(), extraEvents = listOf(Demo.PILL_EVENT), healthAlert = alert,
        settings = settings(WallSettings(layout = layout, location = com.madroid.clockwall.model.Location(12.9716, 77.5946, "Bengaluru"))),
    )

/** Healthcare on the wall: what the state says at different times of the made-up household's day. */
class HealthStateTest {
    @Test fun todaysDosesInOrder() {
        val s = healthState(13, 5)
        assertEquals(
            listOf("8 am Alex Vitamin D TAKEN", "8 am Jamie Iron tablet MISSED", "1 pm Sam Cough syrup DUE",
                "7:30 pm Jamie Allergy syrup LATER", "8 pm Sam Cough syrup LATER", "9:30 pm Alex Eye drops LATER"),
            s.health.today.map { "${s.labels.time(it.dose.time)} ${it.dose.who} ${it.dose.name} ${it.status}" },
        )
        assertEquals(3 to 5, s.health.today.first { it.dose.name == "Cough syrup" }.dose.courseDay)
        assertEquals(listOf("Vitamin D"), s.health.low.map { it.name })        // 2 tablets left, 1 a day
    }

    @Test fun pillEventsLeaveTheWallsEventList() {
        val s = healthState(13, 5)
        assertTrue(s.week.upcoming.none { it.title.startsWith("💊") })
        val off = healthState(13, 5) { it.copy(healthFromCalendar = false) }
        assertTrue(off.week.upcoming.any { it.title.startsWith("💊") })
        assertTrue(off.health.today.none { it.dose.fromCalendar })
    }

    @Test fun theChipSaysWhatMattersMost() {
        assertEquals("Due now · 1 pm|Sam · Cough syrup", chipText(healthState(13, 5))!!.let { "${it.head}|${it.sub}" })
        // Before the syrup is due, Jamie's missed iron shows
        assertEquals("Missed · 8 am|Jamie · Iron tablet", chipText(healthState(12, 30))!!.let { "${it.head}|${it.sub}" })
        // Names hidden: only who
        assertEquals("Sam", chipText(healthState(13, 5) { it.copy(healthHideNames = true) })!!.sub)
        // After the last dose of the day, tomorrow's first
        val late = Demo.state(Demo.at(23, 0), people = true, health = Demo.healthData().let { h ->
            h.copy(ticks = h.ticks + listOf(480, 780, 1200).associate { "x$it" to Tick(Mark.TAKEN, 0) } +
                mapOf("med|iron|2026-03-06|480" to Tick(Mark.SKIPPED, 0), "med|syrup|2026-03-06|780" to Tick(Mark.TAKEN, 0),
                    "med|syrup|2026-03-06|1200" to Tick(Mark.TAKEN, 0), "med|drops|2026-03-06|1290" to Tick(Mark.TAKEN, 0)))
        })
        assertEquals("Tomorrow · 8 am", chipText(late)!!.head)
        assertNull(chipText(Demo.state(Demo.at(13, 5))))
    }

    /** A calendar medicine whose first dose is days away is shown from the first sync, not hidden until then. */
    @Test fun aCalendarMedicineStartingLaterInTheWeekIsShown() {
        val tue = com.madroid.clockwall.model.Event("💊 Sam: Iron tablet 1 tablet", Demo.clock.ms(2026, 2, 10, 14, 0), Demo.clock.ms(2026, 2, 10, 14, 5), false, who = listOf(1))
        val s = Demo.state(Demo.at(14, 35), people = true, extraEvents = listOf(tue))
        assertTrue(s.health.today.isEmpty())
        assertTrue(!s.health.isEmpty)                                              // not "No medicines yet"
        assertEquals(listOf("Sam Iron tablet 10"), s.health.calendar.map { "${it.who} ${it.name} ${Demo.clock.parts(it.time).day}" })
        assertEquals("Next dose · Tue 2 pm|Sam · Iron tablet", chipText(s)!!.let { "${it.head}|${it.sub}" })
        assertTrue(s.week.upcoming.none { it.title.startsWith("💊") })             // still off the event strip
    }

    @Test fun theStoreKeepsOnlyWellFormedMedicines() {
        assertEquals(Demo.MEDICINES, HealthJson.parseMedicines(HealthJson.formatMedicines(Demo.MEDICINES)))
        val bad = """[{"id":"../x","name":"A","times":[480],"start":"2026-03-01"},{"id":"ok","name":"B","times":[],"start":"2026-03-01"},
            {"id":"ok2","name":"C","times":[9999,480],"start":"2026-03-01"},{"id":"ok3","name":"D","times":[480],"start":"nope"}]"""
        assertEquals(listOf("ok2" to listOf(480)), HealthJson.parseMedicines(bad).map { it.id to it.times })
        assertEquals(emptyList<Medicine>(), HealthJson.parseMedicines("not json"))
        val ticks = mapOf("med|a|2026-03-06|480" to Tick(Mark.TAKEN, 5L), "cal|x|1" to Tick(Mark.SKIPPED, 6L))
        assertEquals(ticks, HealthJson.parseTicks(HealthJson.formatTicks(ticks)))
    }

    @Test fun takingADoseUsesUpTheSupply() {
        val meds = Demo.MEDICINES
        val key = "med|syrup|2026-03-06|780"
        val (t1, m1) = HealthJson.applyTick(meds, emptyMap(), key, Mark.TAKEN, 10L)
        assertEquals(75.0, m1.first { it.id == "syrup" }.supply!!, 1e-9)
        val (t2, m2) = HealthJson.applyTick(m1, t1, key, Mark.TAKEN, 11L)          // ticking again changes nothing
        assertEquals(75.0, m2.first { it.id == "syrup" }.supply!!, 1e-9)
        val (t3, m3) = HealthJson.applyTick(m2, t2, key, null, 12L)                // undo gives it back
        assertEquals(80.0, m3.first { it.id == "syrup" }.supply!!, 1e-9)
        assertTrue(t3.isEmpty())
    }

    @Test fun theWizardsSummaryReadsLikeTheDesign() {
        val s = healthState(9, 0)
        val fri = LocalDate(2026, 3, 6)
        val d = Draft(who = "Sam", name = "Cough syrup", dose = "5 ml", times = listOf(20 * 60, 13 * 60), food = Food.AFTER, length = Length.Days(5))
        assertEquals("Sam · Cough syrup 5 ml · 1 pm and 8 pm, after food · every day for 5 days, from today to Tuesday 10 March · 10 doses", summary(s, d, fri))
        val m = d.build("abc", fri)
        assertEquals(LocalDate(2026, 3, 10), m.end)
        assertEquals(listOf(780, 1200), m.times)
        assertEquals(d.copy(times = listOf(780, 1200), length = Length.Until(LocalDate(2026, 3, 10))), Draft.of(m, fri))
        assertTrue(!Draft().ready(0) && !d.copy(times = emptyList()).ready(2))
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
class HealthScreens {
    @get:Rule val compose = createComposeRule()

    private val ticked = mutableListOf<Pair<String, Mark?>>()
    private val saved = mutableListOf<Medicine>()
    private var closed: Boolean? = null
    private var guarded = 0

    private val callbacks = object : WallCallbacks {
        override fun openSettings() {}
        override fun syncNow() {}
        override fun toggleTodo(key: String) {}
        override fun tickDose(key: String, mark: Mark?) { ticked += key to mark }
        override fun saveMedicine(m: Medicine) { saved += m }
        override fun closeHealthAlert(snooze: Boolean) { closed = snooze }
        override fun guardEdit(then: () -> Unit) { guarded++; then() }
    }

    private fun show(s: WallState, overlay: Overlay? = null) {
        compose.mainClock.autoAdvance = false
        compose.setContent { WallScreen(s, null, false, callbacks, initialOverlay = overlay) }
        compose.mainClock.advanceTimeBy(3_000)
    }

    private fun shoot(name: String) = compose.onRoot().captureRoboImage("build/outputs/roborazzi/health/$name.png")

    // ---- The chip keeps to the free spot on every layout ----

    private fun chipSpot(l: Layout) {
        show(healthState(13, 5, l))
        val chip = compose.onNodeWithTag(HealthTags.CHIP, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().size
        listOf(Tags.TIME, Tags.DATE, Tags.WEATHER, Tags.PANEL).forEach { tag ->
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().forEach {
                assertTrue("$l: the medicines card covers the $tag", !chip.overlaps(it.boundsInRoot))
            }
        }
        assertTrue("$l: on screen", chip.left >= 0 && chip.top >= 0 && chip.right <= root.width && chip.bottom <= root.height)
        shoot("wall-${l.letter.uppercase()}")
    }

    @Test fun wallA() = chipSpot(Layout.A)
    @Test fun wallB() = chipSpot(Layout.B)
    @Test fun wallC() = chipSpot(Layout.C)
    @Test fun wallD() = chipSpot(Layout.D)
    @Test fun wallE() = chipSpot(Layout.E)
    @Test fun wallF() = chipSpot(Layout.F)
    @Test fun wallG() = chipSpot(Layout.G)
    @Test fun wallH() = chipSpot(Layout.H)

    /** "Next dose · 9:30 pm" used to be cut off; now it shrinks to fit. */
    @Test fun longChipTextFits() {
        val h = Demo.healthData()
        val done = h.ticks + listOf("med|iron|2026-03-06|480", "med|syrup|2026-03-06|780", "med|syrup|2026-03-06|1200")
            .associateWith { Tick(Mark.TAKEN, Demo.at(20, 5)) }
        show(Demo.state(Demo.at(20, 10), Layout.C, people = true, health = h.copy(ticks = done)))
        shoot("wall-C-evening")
        val texts = compose.onAllNodesWithText("Next dose · 9:30 pm", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(1, texts.size)
        val chip = compose.onNodeWithTag(HealthTags.CHIP, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val line = texts[0].boundsInRoot
        assertTrue("the line fits in the chip", line.right <= chip.right + 1)
        val layout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onAllNodesWithText("Next dose · 9:30 pm", useUnmergedTree = true)[0]
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layout) }
        assertTrue("not cut off with …", !layout[0].isLineEllipsized(0))
    }

    /** On the wall it's called Healthcare; the button opens the page. */
    @Test fun tapBarSaysHealthcare() {
        show(healthState(13, 5))
        // A tap on the sky, as TimerTest does: the tap lands on waitForIdle, then the clock moves (the bar stays 5 s).
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.6f, height * 0.33f)) }
        compose.waitForIdle()
        repeat(5) { compose.mainClock.advanceTimeBy(100) }
        shoot("wall-tap-bar")
        compose.onNodeWithTag(HealthTags.BUTTON).assertTextEquals("Healthcare")
        assertEquals(0, compose.onAllNodesWithText("Medicines").fetchSemanticsNodes().size)
        shoot("wall-tap-bar")
        compose.onNodeWithTag(HealthTags.BUTTON).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithTag(HealthTags.PAGE, useUnmergedTree = true).assertExists()
    }

    @Test fun offInSettingsMeansNoChip() {
        show(healthState(13, 5) { it.copy(healthOnWall = false) })
        assertEquals(0, compose.onAllNodesWithTag(HealthTags.CHIP).fetchSemanticsNodes().size)
    }

    // ---- The page ----

    @Test fun chipOpensThePageAndDosesTick() {
        show(healthState(13, 5))
        compose.onNodeWithTag(HealthTags.CHIP).performClick()
        compose.waitForIdle()                                   // the tap lands, then the clock moves
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Healthcare").assertExists()
        compose.onNodeWithText("Mark taken").performClick()
        compose.onNodeWithText("Taken late").performClick()
        assertEquals(listOf("med|syrup|2026-03-06|780" to Mark.TAKEN, "med|iron|2026-03-06|480" to Mark.TAKEN), ticked)
        shoot("page-today")
    }

    @Test fun pageWeek() {
        show(healthState(13, 5), Overlay.HEALTH)
        compose.onNodeWithTag("health-tab-Week").performClick()
        compose.mainClock.advanceTimeBy(500)
        shoot("page-week")
    }

    @Test fun pageAll() {
        show(healthState(13, 5), Overlay.HEALTH)
        compose.onNodeWithTag("health-tab-All medicines").performClick()
        compose.mainClock.advanceTimeBy(500)
        shoot("page-all")
    }

    @Test fun pageJustSam() {
        show(healthState(13, 5), Overlay.HEALTH)
        compose.onNodeWithTag("health-who-Sam").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertEquals(0, compose.onAllNodesWithText("Vitamin D 1 tablet").fetchSemanticsNodes().size)
        shoot("page-sam")
    }

    @Test fun pageAllWithACalendarMedicineNextWeek() {
        val tue = com.madroid.clockwall.model.Event("💊 Sam: Iron tablet 1 tablet", Demo.clock.ms(2026, 2, 10, 14, 0), Demo.clock.ms(2026, 2, 10, 14, 5), false, desc = "After food", who = listOf(1))
        show(Demo.state(Demo.at(14, 35), people = true, extraEvents = listOf(tue)), Overlay.HEALTH)
        shoot("page-today-nothing-yet")
        compose.onNodeWithTag("health-tab-All medicines").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        shoot("page-all-calendar-next-week")
    }

    @Test fun pageEmpty() {
        show(Demo.state(Demo.at(13, 5), people = true), Overlay.HEALTH)
        shoot("page-empty")
    }

    @Test fun pageClosesAfterTwoMinutes() {
        show(healthState(13, 5), Overlay.HEALTH)
        compose.mainClock.advanceTimeBy(115_000)                 // 118 s since it opened
        compose.onNodeWithTag(HealthTags.PAGE, useUnmergedTree = true).assertExists()
        compose.mainClock.advanceTimeBy(3_000)
        assertEquals(0, compose.onAllNodesWithTag(HealthTags.PAGE).fetchSemanticsNodes().size)
    }

    // ---- The reminder ----

    @Test fun reminder() {
        show(healthState(13, 0, alert = true))
        shoot("reminder")
        compose.onNodeWithText("Taken").performClick()
        assertEquals(listOf("med|syrup|2026-03-06|780" to Mark.TAKEN), ticked)
        compose.onNodeWithText("Remind me in 10 minutes").performClick()
        assertEquals(true, closed)
    }

    @Test fun reminderGoesAfterTwoMinutes() {
        show(healthState(13, 0, alert = true))
        compose.mainClock.advanceTimeBy(121_000)
        assertEquals(false, closed)
    }

    // ---- Adding a medicine ----

    /** The design's own example (docs/designs/MedStep1–4), step by step. */
    @Test fun addInFourSteps() {
        show(healthState(9, 0), Overlay.HEALTH)
        compose.onNodeWithTag("health-tab-All medicines").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Add a medicine").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertEquals(1, guarded)
        shoot("add-1-who")
        compose.onNodeWithText("Sam").performClick()                    // a person goes straight on
        compose.mainClock.advanceTimeBy(300)
        compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextInput("Cough syrup")
        compose.onNodeWithText("5 ml").performClick()
        compose.mainClock.advanceTimeBy(500)
        shoot("add-2-what")
        compose.onNodeWithTag(WizardTags.NEXT, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Afternoon").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Evening").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("After food").performClick()
        compose.mainClock.advanceTimeBy(500)
        shoot("add-3-when")
        compose.onNodeWithTag(WizardTags.NEXT, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("5 days").performClick()
        compose.mainClock.advanceTimeBy(500)
        shoot("add-4-how-long")
        compose.onNodeWithTag(WizardTags.SAVE, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        val m = saved.single()
        assertEquals(listOf("Sam", "Cough syrup", "5 ml", "[780, 1200]", "AFTER", "2026-03-10"),
            listOf(m.who, m.name, m.dose, m.times.toString(), m.food.name, m.end.toString()))
    }

    @Test fun changeATime() {
        show(healthState(9, 0), Overlay.HEALTH)
        compose.onNodeWithTag("health-tab-All medicines").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onAllNodesWithText("Edit")[0].performClick()                  // Sam's cough syrup, 1 pm and 8 pm
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag(WizardTags.NEXT, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag(WizardTags.NEXT, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("1:00 pm").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("+ 15 min").performClick()
        compose.mainClock.advanceTimeBy(500)
        shoot("add-3-change-time")
        compose.onNodeWithTag(WizardTags.NEXT, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Who").performClick()                          // a finished step can be tapped
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag(WizardTags.NEXT, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag(WizardTags.NEXT, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag(WizardTags.NEXT, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag(WizardTags.SAVE, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        assertEquals(listOf(795, 1200), saved.single().times)
        assertEquals("syrup", saved.single().id)
    }

    @Test fun someoneElse() {
        show(healthState(9, 0), Overlay.HEALTH)
        compose.onNodeWithTag("health-tab-All medicines").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Add a medicine").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Someone else").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("Robin")
        compose.mainClock.advanceTimeBy(500)
        shoot("add-1-someone-else")
    }

    @Test fun settingsMedicines() {
        val s = healthState(13, 5)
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
            }, initial = Section.MEDICINES)
        }
        shoot("settings")
        compose.onNodeWithText("Vitamin D", substring = true).performScrollTo()
        shoot("settings-list")
    }
}
