package com.madroid.clockwall

import com.madroid.clockwall.air.AirData
import com.madroid.clockwall.data.WallData
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.events.CalendarData
import com.madroid.clockwall.model.HOUR_MS
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.model.Location
import com.madroid.clockwall.model.WallClock
import com.madroid.clockwall.system.BatteryState
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.WallStateFactory
import com.madroid.clockwall.weather.Forecast
import com.madroid.clockwall.weather.WeatherData
import kotlinx.datetime.TimeZoneContext

/** A made-up household on Friday 6 March 2026 in Bengaluru, for screenshots. No real calendar is involved. */
object Demo {
    val zone = TimeZoneContext.System.get("Asia/Kolkata")
    val clock = WallClock(zone)

    private fun res(name: String) = Demo::class.java.classLoader!!.getResource("screens/$name")!!.readText()
    private val ics = res("demo.ics")
    private val forecast = Forecast.parse(res("weather.json"))!!
    private val air = AirData.parse(res("air.json"))

    /** The four times of day the screenshots are taken at (sunrise 06:31, sunset 18:25). */
    enum class Time(val hour: Int, val minute: Int) { DAWN(6, 40), NOON(12, 30), SUNSET(18, 20), NIGHT(21, 30) }

    fun at(hour: Int, minute: Int): Long = clock.ms(2026, 2, 6, hour, minute)

    fun state(
        now: Long,
        layout: Layout = Layout.A,
        settings: WallSettings = WallSettings(layout = layout, location = Location(12.9716, 77.5946, "Bengaluru")),
        battery: BatteryState? = BatteryState(100, pluggedIn = true, charging = false),
        ticks: Map<String, Long> = mapOf("water the plants" to now - 2 * HOUR_MS),
        /** Alex, Sam and Jamie, each with their own calendar (a colour per person). */
        people: Boolean = false,
        /** Healthcare: the medicines and ticks, and extra calendar events (💊 ones). */
        health: com.madroid.clockwall.data.HealthData = com.madroid.clockwall.data.HealthData(),
        extraEvents: List<com.madroid.clockwall.model.Event> = emptyList(),
        healthAlert: Boolean = false,
        /** Meal plan: the week's meals and favourites. */
        meals: com.madroid.clockwall.data.MealData = com.madroid.clockwall.data.MealData(),
    ): WallState {
        val p = clock.parts(now)
        val isDay = if (p.hour in 7..18) 1 else 0
        // The forecast was just downloaded, so "now" in it matches the screenshot's time.
        val i = forecast.hourly!!.time!!.indexOf(clock.isoLocalString(now))
        val f = forecast.copy(current = forecast.current!!.copy(
            temperature = forecast.hourly!!.temperature?.getOrNull(i) ?: 27.0, isDay = isDay, weatherCode = if (isDay == 1) 2 else 1,
        ))
        val data = WallData(
            ics = ics, calendarUpdated = now - 6 * 60_000,
            weather = WeatherData(f, now - 10 * 60_000, "Bengaluru"),
            air = air, airUpdated = now - 20 * 60_000,
        )
        if (people) {
            val who = PEOPLE.map { (id, name, color) -> com.madroid.clockwall.data.PersonEntry(id, name, color) }
            val texts = PEOPLE.associate { it.first to res("demo-${it.first}.ics") }
            val pdata = data.copy(personIcs = texts, personUpdated = texts.mapValues { now - 6 * 60_000 })
            val s = settings.copy(ticks = ticks, people = who)
            val cal = CalendarData.from(ics, who.map { texts[it.id] }, who.map { it.name }, s.matchNames, now, clock).let { it.copy(events = (it.events + extraEvents).sortedBy { e -> e.start }) }
            return WallStateFactory.build(now, zone, s, pdata, cal, battery, hasCalendarUrl = true, personLinks = texts.keys, healthData = health, healthAlert = healthAlert, mealData = meals)
                .copy(source = com.madroid.clockwall.events.CalendarSource(ics, who.map { texts[it.id] }, who.map { it.name }, s.matchNames))
        }
        val s = settings.copy(ticks = ticks)
        val cal = CalendarData.from(ics, now, clock).let { it.copy(events = (it.events + extraEvents).sortedBy { e -> e.start }) }
        return WallStateFactory.build(now, zone, s, data, cal, battery, hasCalendarUrl = true, healthData = health, healthAlert = healthAlert, mealData = meals)
            .copy(source = com.madroid.clockwall.events.CalendarSource(ics))
    }

    /**
     * A made-up household's medicines. Sam: cough syrup after food at 1 pm and 8 pm, day 3 of 5. Alex: vitamin D at
     * 8 am (taken 8:04, nearly run out) and eye drops at night. Jamie: half an iron tablet at 8 am on Mon, Wed and
     * Fri (not ticked, so missed by noon).
     */
    val MEDICINES = listOf(
        com.madroid.clockwall.health.Medicine("syrup", "Cough syrup", "5 ml", "Sam", listOf(13 * 60, 20 * 60), com.madroid.clockwall.health.Food.AFTER,
            start = kotlinx.datetime.LocalDate(2026, 3, 4), end = kotlinx.datetime.LocalDate(2026, 3, 8), note = "Shake well", supply = 80.0),
        com.madroid.clockwall.health.Medicine("vitd", "Vitamin D", "1 tablet", "Alex", listOf(8 * 60), com.madroid.clockwall.health.Food.WITH,
            start = kotlinx.datetime.LocalDate(2026, 1, 1), supply = 2.0),
        com.madroid.clockwall.health.Medicine("iron", "Iron tablet", "½ tablet", "Jamie", listOf(8 * 60), rule = com.madroid.clockwall.health.DayRule.WEEKDAYS,
            weekdays = setOf(1, 3, 5), start = kotlinx.datetime.LocalDate(2026, 2, 1)),
        com.madroid.clockwall.health.Medicine("drops", "Eye drops", "1 drop", "Alex", listOf(21 * 60 + 30), start = kotlinx.datetime.LocalDate(2026, 2, 20)),
    )

    /** Ticks for this week: mostly taken, one skipped, Jamie's missed on Wednesday. */
    fun healthData(): com.madroid.clockwall.data.HealthData {
        val t = mutableMapOf<String, com.madroid.clockwall.health.Tick>()
        val taken = com.madroid.clockwall.health.Mark.TAKEN
        for (d in 0..5) {
            val day = if (d == 0) "2026-02-28" else "2026-03-0$d"
            val (mo, dd) = if (d == 0) 1 to 28 else 2 to d
            t["med|vitd|$day|480"] = com.madroid.clockwall.health.Tick(taken, clock.ms(2026, mo, dd, 8, 10))
            t["med|drops|$day|1290"] = com.madroid.clockwall.health.Tick(if (d == 3) com.madroid.clockwall.health.Mark.SKIPPED else taken, clock.ms(2026, mo, dd, 21, 40))
        }
        t["med|iron|2026-03-02|480"] = com.madroid.clockwall.health.Tick(taken, clock.ms(2026, 2, 2, 8, 20))
        for (d in 4..5) for (m in listOf(780, 1200)) t["med|syrup|2026-03-0$d|$m"] = com.madroid.clockwall.health.Tick(taken, clock.ms(2026, 2, d, m / 60, 5))
        t["med|vitd|2026-03-06|480"] = com.madroid.clockwall.health.Tick(taken, clock.ms(2026, 2, 6, 8, 4))
        return com.madroid.clockwall.data.HealthData(MEDICINES, t)
    }

    /** A 💊 event from Sam's phone: Jamie's allergy syrup at 7:30 pm. */
    val PILL_EVENT = com.madroid.clockwall.model.Event("💊 Jamie: Allergy syrup 2.5 ml", at(19, 30), at(19, 45), false, desc = "After food.")

    /**
     * A made-up South Indian week of meals (Mon 2 – Sun 8 March 2026), with gaps to fill: dosa every Friday night,
     * leftovers on Tuesday, Sam out for Friday lunch, greens only on Wednesday, and plates from the week before so
     * there are favourites (some with greens and fruit for Fill the gaps to lean on).
     */
    fun mealData(): com.madroid.clockwall.data.MealData {
        fun d(day: Int) = kotlinx.datetime.LocalDate(2026, 3, day)
        val B = com.madroid.clockwall.meals.Slot.BREAKFAST
        val L = com.madroid.clockwall.meals.Slot.LUNCH
        val D = com.madroid.clockwall.meals.Slot.DINNER
        fun e(slot: com.madroid.clockwall.meals.Slot, day: Int, dish: String) = com.madroid.clockwall.meals.Entry(slot, com.madroid.clockwall.meals.Meal(dish), date = d(day))
        fun before(slot: com.madroid.clockwall.meals.Slot, day: Int, dish: String) =
            com.madroid.clockwall.meals.Entry(slot, com.madroid.clockwall.meals.Meal(dish), date = kotlinx.datetime.LocalDate(2026, 2, day))
        val entries = listOf(
            e(B, 2, "Idli, sambar, coconut chutney"), e(L, 2, "Rice, sambar, beans poriyal, rasam, curd"), e(D, 2, "Chapati, kurma"),
            e(B, 3, "Pesarattu, coconut chutney"),
            com.madroid.clockwall.meals.Entry(L, com.madroid.clockwall.meals.Meal("", kind = com.madroid.clockwall.meals.Kind.LEFTOVERS, leftoversOf = "Chapati, kurma"), date = d(3)),
            e(D, 3, "Ragi mudde, saaru"),
            e(B, 4, "Ragi dosa, coconut chutney"), e(L, 4, "Rice, keerai kootu, curd"),
            e(B, 5, "Pongal, sambar"), e(L, 5, "Bisi bele bath, curd"), e(D, 5, "Chapati, egg curry"),
            e(B, 6, "Upma, coconut chutney"),
            com.madroid.clockwall.meals.Entry(L, com.madroid.clockwall.meals.Meal("Lemon rice, curd", out = setOf("Sam")), date = d(6)),
            com.madroid.clockwall.meals.Entry(D, com.madroid.clockwall.meals.Meal("Dosa, coconut chutney"), weekday = 5),
            e(B, 7, "Masala dosa, sambar"),
            before(L, 23, "Rice, sambar, cabbage thoran, curd"), before(L, 24, "Rice, molagootal, curd"), before(L, 25, "Curd rice, banana"),
            before(L, 26, "Rice, rasam, beans poriyal"), before(D, 23, "Chapati, dal"), before(D, 24, "Rasam rice, papaya"), before(D, 25, "Chapati, palak dal"),
        )
        return com.madroid.clockwall.data.MealData(entries)
    }

    /** id, name and colour (coral, sky, violet). */
    val PEOPLE = listOf(Triple("alex", "Alex", 0), Triple("sam", "Sam", 4), Triple("jamie", "Jamie", 5))

    private fun WallClock.isoLocalString(t: Long): String {
        val p = parts(t)
        fun two(n: Int) = if (n < 10) "0$n" else "$n"
        return "${p.year}-${two(p.month.ordinal + 1)}-${two(p.day)}T${two(p.hour)}:00"
    }
}
