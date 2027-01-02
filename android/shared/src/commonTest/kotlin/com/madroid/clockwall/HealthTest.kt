package com.madroid.clockwall

import com.madroid.clockwall.health.DayRule
import com.madroid.clockwall.health.DoseStatus
import com.madroid.clockwall.health.Food
import com.madroid.clockwall.health.Health
import com.madroid.clockwall.health.Mark
import com.madroid.clockwall.health.Medicine
import com.madroid.clockwall.health.Tick
import com.madroid.clockwall.model.Event
import com.madroid.clockwall.model.WallClock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Healthcare: schedules, 💊 calendar events, dose status and supply. Made-up people and medicines only. */
class HealthTest {
    private val clock = WallClock(TimeZoneContext.System.get("Asia/Kolkata"))
    private val names = listOf("Alex", "Sam", "Jamie")
    private val fri = LocalDate(2026, 3, 6)
    private fun at(d: Int, h: Int, m: Int = 0) = clock.ms(2026, 2, d, h, m)

    private val syrup = Medicine("m1", "Cough syrup", "5 ml", "Sam", listOf(20 * 60, 13 * 60), Food.AFTER, start = fri, end = Health.courseEnd(fri, 5), supply = 100.0)
    private val iron = Medicine("m2", "Iron tablet", "1 tablet", "Jamie", listOf(8 * 60), rule = DayRule.WEEKDAYS, weekdays = setOf(1, 3, 5), start = LocalDate(2026, 3, 1))
    private val drops = Medicine("m3", "Eye drops", "1 drop", "Alex", listOf(21 * 60 + 30), rule = DayRule.OTHER, start = LocalDate(2026, 3, 4))

    @Test fun schedulesFollowTheirDays() {
        val today = Health.dosesOn(at(6, 0), listOf(syrup, iron, drops), emptyList(), names, clock)
        assertEquals(listOf("Iron tablet 8:0", "Cough syrup 13:0", "Cough syrup 20:0", "Eye drops 21:30"),
            today.map { "${it.name} ${clock.parts(it.time).hour}:${clock.parts(it.time).minute}" })
        assertEquals(1 to 5, today[1].courseDay)
        // Saturday: no iron (Mon, Wed, Fri), no eye drops (every other day from Wednesday)
        assertEquals(listOf("Cough syrup", "Cough syrup"), Health.dosesOn(at(7, 0), listOf(syrup, iron, drops), emptyList(), names, clock).map { it.name })
        // The course ends on Tuesday 10th
        assertEquals(2, Health.dosesOn(at(10, 0), listOf(syrup), emptyList(), names, clock).size)
        assertEquals(0, Health.dosesOn(at(11, 0), listOf(syrup), emptyList(), names, clock).size)
        assertEquals(0, Health.dosesOn(at(5, 0), listOf(syrup), emptyList(), names, clock).size)
    }

    @Test fun statusFromTicksAndTime() {
        val d = Health.dosesOn(at(6, 0), listOf(syrup), emptyList(), names, clock).first()    // 1 pm
        assertEquals(DoseStatus.LATER, Health.status(d, emptyMap(), at(6, 12, 59)))
        assertEquals(DoseStatus.DUE, Health.status(d, emptyMap(), at(6, 13)))
        assertEquals(DoseStatus.DUE, Health.status(d, emptyMap(), at(6, 14, 59)))
        assertEquals(DoseStatus.MISSED, Health.status(d, emptyMap(), at(6, 15)))
        assertEquals(DoseStatus.TAKEN, Health.status(d, mapOf(d.key to Tick(Mark.TAKEN, at(6, 13, 5))), at(6, 16)))
        assertEquals(DoseStatus.SKIPPED, Health.status(d, mapOf(d.key to Tick(Mark.SKIPPED, at(6, 13, 5))), at(6, 16)))
    }

    @Test fun calendarEventsStartingWithAPillAreDoses() {
        val ev = Event("💊 Sam: Cough syrup 5 ml", at(6, 13), at(6, 13, 30), false, desc = "After food. Shake well.")
        val d = Health.fromEvent(ev, names)!!
        assertEquals(listOf("Sam", "Cough syrup", "5 ml", "Shake well"), listOf(d.who, d.name, d.dose, d.note))
        assertEquals(Food.AFTER, d.food)
        assertTrue(d.fromCalendar)
        // In someone's own calendar the name can be left out
        val own = Health.fromEvent(Event("💊 Vitamin D 1000 IU", at(6, 8), at(6, 8), false, who = listOf(0)), names)!!
        assertEquals(listOf("Alex", "Vitamin D", "1000 IU"), listOf(own.who, own.name, own.dose))
        assertNull(Health.fromEvent(Event("Sam: dentist", at(6, 9), at(6, 10), false), names))
        assertNull(Health.fromEvent(Event("💊", at(6, 9), at(6, 10), false), names))
        assertEquals("Eye drops" to "", Health.splitDose("Eye drops"))
        assertEquals("Omega-3" to "2 capsules", Health.splitDose("Omega-3 2 capsules"))
        // Both at once: one list, in time order
        val all = Health.dosesOn(at(6, 0), listOf(iron), listOf(ev, Event("Piano", at(6, 16), at(6, 17), false)), names, clock)
        assertEquals(listOf("Iron tablet", "Cough syrup"), all.map { it.name })
    }

    /** A weekly 💊 event in Sam's own calendar that starts next Tuesday: found all week, a dose on Tuesday. */
    @Test fun aWeeklyPillEventFromAPersonsCalendar() {
        val sam = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nDTSTART;TZID=Asia/Kolkata:20260310T140000\r\nDTEND;TZID=Asia/Kolkata:20260310T140500\r\n" +
            "RRULE:FREQ=WEEKLY;WKST=SU;COUNT=12;BYDAY=TU\r\nUID:pill@example.com\r\nSUMMARY:\uD83D\uDC8A Sam: Iron tablet 1 tablet\r\n" +
            "DESCRIPTION:After food\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"
        val friday = at(6, 14, 35)
        val cal = com.madroid.clockwall.events.CalendarData.from(null, listOf(null, sam, null), names, true, friday, clock)
        val pills = cal.events.filter { Health.isMedicineTitle(it.title) }
        assertEquals(listOf(10), pills.map { clock.parts(it.start).day })             // this week's only instance
        assertEquals(0, Health.dosesOn(clock.midnight(friday), emptyList(), pills, names, clock).size)
        val tue = Health.dosesOn(at(10, 0), emptyList(), pills, names, clock).single()
        assertEquals(listOf("Sam", "Iron tablet", "1 tablet", "AFTER", "14"), listOf(tue.who, tue.name, tue.dose, tue.food.name, clock.parts(tue.time).hour.toString()))
    }

    @Test fun supplyAndPruning() {
        assertEquals(0.5, Health.amount("½ tablet"))
        assertEquals(2.0, Health.amount("2 tablets"))
        assertNull(Health.amount("a little"))
        assertEquals(10.0, Health.daysLeft(syrup)!!, 1e-9)                   // 100 ml, 5 ml twice a day
        assertFalse(Health.runningLow(syrup))
        assertTrue(Health.runningLow(syrup.copy(supply = 30.0)))            // 3 days left
        val ticks = mapOf("old" to Tick(Mark.TAKEN, at(1, 8) - Health.KEEP_MS), "new" to Tick(Mark.TAKEN, at(6, 8)))
        assertEquals(setOf("new"), Health.prune(ticks, at(6, 9)).keys)
    }
}
