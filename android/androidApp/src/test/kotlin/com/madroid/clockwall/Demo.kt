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
            val cal = CalendarData.from(ics, who.map { texts[it.id] }, who.map { it.name }, s.matchNames, now, clock)
            return WallStateFactory.build(now, zone, s, pdata, cal, battery, hasCalendarUrl = true, personLinks = texts.keys)
                .copy(source = com.madroid.clockwall.events.CalendarSource(ics, who.map { texts[it.id] }, who.map { it.name }, s.matchNames))
        }
        val s = settings.copy(ticks = ticks)
        return WallStateFactory.build(now, zone, s, data, CalendarData.from(ics, now, clock), battery, hasCalendarUrl = true)
            .copy(source = com.madroid.clockwall.events.CalendarSource(ics))
    }

    /** id, name and colour (coral, sky, violet). */
    val PEOPLE = listOf(Triple("alex", "Alex", 0), Triple("sam", "Sam", 4), Triple("jamie", "Jamie", 5))

    private fun WallClock.isoLocalString(t: Long): String {
        val p = parts(t)
        fun two(n: Int) = if (n < 10) "0$n" else "$n"
        return "${p.year}-${two(p.month.ordinal + 1)}-${two(p.day)}T${two(p.hour)}:00"
    }
}
