package com.madroid.clockwall.ui

import com.madroid.clockwall.SyncRecord
import com.madroid.clockwall.air.AirQuality
import com.madroid.clockwall.air.Aqi
import com.madroid.clockwall.data.WallData
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.events.CalendarData
import com.madroid.clockwall.events.Countdown
import com.madroid.clockwall.events.Countdowns
import com.madroid.clockwall.events.Labels
import com.madroid.clockwall.events.Week
import com.madroid.clockwall.model.Event
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.model.WallClock
import com.madroid.clockwall.sky.LightState
import com.madroid.clockwall.sky.Sky
import com.madroid.clockwall.sky.SunHours
import com.madroid.clockwall.system.BatteryState
import com.madroid.clockwall.todo.Todo
import com.madroid.clockwall.todo.TodoState
import com.madroid.clockwall.weather.Weather
import com.madroid.clockwall.weather.WeatherView
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** A person as the wall shows them: their colour and initial, and for Settings, whether their calendar works. */
data class PersonUi(
    val id: String,
    val name: String,
    val colorIndex: Int,
    val hasLink: Boolean = true,
    val updated: Long? = null,
    val eventsThisWeek: Int = 0,
) {
    val color: androidx.compose.ui.graphics.Color get() = personColor(colorIndex)
    val initial: String get() = com.madroid.clockwall.people.People.initial(name)
}

fun personColor(i: Int): androidx.compose.ui.graphics.Color {
    val hex = com.madroid.clockwall.people.People.COLORS.getOrNull(i)?.second ?: com.madroid.clockwall.people.People.FAMILY_COLOR
    return androidx.compose.ui.graphics.Color(0xFF000000 or hex.removePrefix("#").toLong(16))
}

/** A dose and where it stands. */
data class DoseUi(val dose: com.madroid.clockwall.health.Dose, val status: com.madroid.clockwall.health.DoseStatus, val tick: com.madroid.clockwall.health.Tick?)

/**
 * Meal plan on the wall (Android only): the plan as saved, the 🍽 calendar events seen, and the meal the wall shows
 * next ([next], null when nothing is planned or the wall card is off). The page works out any week from these.
 */
data class MealView(
    val data: com.madroid.clockwall.data.MealData = com.madroid.clockwall.data.MealData(),
    val events: List<com.madroid.clockwall.model.Event> = emptyList(),
    val next: Pair<com.madroid.clockwall.meals.Slot, com.madroid.clockwall.meals.Meal>? = null,
    val nextIsTomorrow: Boolean = false,
)

/** Healthcare on the wall (Android only): today's doses, the medicine list, and whether the reminder is showing. */
data class HealthView(
    val today: List<DoseUi> = emptyList(),
    /** The first dose after today, within the week: tomorrow's, or the next day a medicine is taken. */
    val later: com.madroid.clockwall.health.Dose? = null,
    /**
     * Each medicine from the calendar (💊 events) in the coming week, as its next dose. Shown in All medicines
     * from the moment it's synced, so one that starts on Tuesday isn't invisible until then.
     */
    val calendar: List<com.madroid.clockwall.health.Dose> = emptyList(),
    val medicines: List<com.madroid.clockwall.health.Medicine> = emptyList(),
    val ticks: Map<String, com.madroid.clockwall.health.Tick> = emptyMap(),
    /** The reminder card is up (dose time, or after "remind me in 10 minutes"). */
    val alert: Boolean = false,
) {
    val due: List<DoseUi> get() = today.filter { it.status == com.madroid.clockwall.health.DoseStatus.DUE }
    val missed: List<DoseUi> get() = today.filter { it.status == com.madroid.clockwall.health.DoseStatus.MISSED }
    /** The next doses still to come today: everyone's at the same time. */
    val next: List<DoseUi> get() {
        val first = today.firstOrNull { it.status == com.madroid.clockwall.health.DoseStatus.LATER } ?: return emptyList()
        return today.filter { it.status == com.madroid.clockwall.health.DoseStatus.LATER && it.dose.time == first.dose.time }
    }
    val low: List<com.madroid.clockwall.health.Medicine> get() = medicines.filter { com.madroid.clockwall.health.Health.runningLow(it) }
    val isEmpty: Boolean get() = medicines.isEmpty() && today.isEmpty() && later == null && calendar.isEmpty()
}

/** Everything on the wall at one moment. Every layout is a pure function of this. */
data class WallState(
    val now: Long,
    val clock: WallClock,
    val labels: Labels,
    val settings: WallSettings,
    val night: Boolean,
    val week: Week,
    val todo: TodoState,
    /** Countdown chips under the date: up to 2, or 1 in layout D. */
    val countdowns: List<Countdown>,
    val firstCountdown: Event?,
    /** "Rain likely 3 – 6 pm (75%)" when the rain alert is on and there's rain coming. */
    val rain: String?,
    val air: AirQuality?,
    val sun: SunHours,
    val light: LightState,
    val moonPhase: Double,
    val battery: BatteryState?,
    val weatherView: WeatherView?,
    val calendarUpdated: Long?,
    val status: Status,
    /** Whose events are whose: [Event.who] indexes this list. Empty with just the family calendar. */
    val people: List<PersonUi> = emptyList(),
    /** The whole calendar files, so the month view can show any month. Null with no calendar. */
    val source: com.madroid.clockwall.events.CalendarSource? = null,
    val health: HealthView = HealthView(),
    val meals: MealView = MealView(),
) {
    val layout: Layout get() = settings.layout
    val hasEvents: Boolean get() = settings.showEvents && week.upcoming.isNotEmpty()
    val rainShort: String? get() = Weather.shortRain(rain)
    /** AQI shown on the big layouts only when it's worse than Satisfactory. */
    val airBad: AirQuality? get() = air?.takeIf { it.aqi > 100 }
    val today: Long get() = week.today

    /** The battery badge: always in the standard layouts (if on), and in the big ones only when unplugged. */
    val batteryBadge: BatteryState?
        get() {
            val b = battery ?: return null
            if (!settings.showBattery) return null
            if (layout.isBig && b.pluggedIn) return null
            return b
        }

    /** Words for Settings, as the web version's status lines. */
    data class Status(
        val calendar: String,
        val weather: String,
        val air: String,
        val battery: String,
        val lastSync: SyncRecord?,
        val hasCalendarUrl: Boolean,
    )
}

object WallStateFactory {
    fun build(
        now: Long,
        zone: TimeZone,
        settings: WallSettings,
        data: WallData,
        calendar: CalendarData,
        battery: BatteryState?,
        preview: Boolean = false,
        hasCalendarUrl: Boolean = data.ics != null,
        lastSync: SyncRecord? = null,
        personLinks: Set<String>? = null,
        healthData: com.madroid.clockwall.data.HealthData = com.madroid.clockwall.data.HealthData(),
        healthAlert: Boolean = false,
        mealData: com.madroid.clockwall.data.MealData = com.madroid.clockwall.data.MealData(),
    ): WallState {
        val calendarRaw = calendar
        val clock = WallClock(zone)
        // 🍽 events are meals, not events: they leave the strip, the week view and the countdowns, like 💊 doses.
        val M = com.madroid.clockwall.meals.Meals
        val plates = if (settings.mealsFromCalendar) calendarRaw.events.filter { M.isMealTitle(it.title) } else emptyList()
        val calendarIn = if (!settings.mealsFromCalendar) calendarRaw else calendarRaw.copy(
            events = calendarRaw.events.filterNot { M.isMealTitle(it.title) },
            countdownEvents = calendarRaw.countdownEvents.filterNot { M.isMealTitle(it.title) },
        )
        // 💊 events are doses, not events: they leave the strip, the week view and the countdowns.
        val pills = if (settings.healthFromCalendar) calendarIn.events.filter { com.madroid.clockwall.health.Health.isMedicineTitle(it.title) } else emptyList()
        @Suppress("NAME_SHADOWING")
        val calendar = if (!settings.healthFromCalendar) calendarIn else calendarIn.copy(
            events = calendarIn.events.filterNot { com.madroid.clockwall.health.Health.isMedicineTitle(it.title) },
            countdownEvents = calendarIn.countdownEvents.filterNot { com.madroid.clockwall.health.Health.isMedicineTitle(it.title) },
        )
        val labels = Labels(clock, settings.h24)
        val week = Week.build(calendar.events, data.weather, data.air != null, settings.showWeather, now, clock)
        val todo = Todo.state(calendar.todoEvents, settings.ticks, now, settings.showTodos, ready = data.ics != null || data.personIcs.isNotEmpty())
        val today = week.today
        val maxChips = if (settings.layout == Layout.D) 1 else 2
        val airAny = Aqi.of(data.air, data.airUpdated, now, clock)
        val sun = Sky.sunTimes(data.weather, now, clock, settings.location)
        val hour = clock.parts(now).hour
        return WallState(
            now = now,
            clock = clock,
            labels = labels,
            settings = settings,
            night = Sky.isNight(hour, settings.nightOn, settings.nightFrom, settings.nightTo, preview),
            week = week,
            todo = todo,
            countdowns = Countdowns.chips(calendar.countdownEvents, today, settings.countdownMode, maxChips, clock),
            firstCountdown = Countdowns.first(calendar.countdownEvents, today, settings.countdownMode, clock),
            rain = if (settings.showWeather && settings.showRain) Weather.rainAlert(data.weather, now, clock, labels::hour) else null,
            air = if (settings.showWeather && settings.showAq) airAny else null,
            sun = sun,
            light = Sky.lightState(now, clock, sun, settings.layout),
            moonPhase = Sky.moonPhase(now),
            battery = battery,
            weatherView = WeatherView.build(data.weather, airAny, now, clock, labels),
            calendarUpdated = data.calendarUpdated ?: data.personUpdated.values.maxOrNull(),
            health = health(now, clock, settings, healthData, pills, healthAlert),
            meals = meals(now, clock, settings, mealData, plates),
            people = settings.people.mapIndexed { i, p ->
                PersonUi(p.id, p.name, p.color, personLinks?.contains(p.id) ?: true, data.personUpdated[p.id], week.upcoming.count { i in it.who })
            },
            status = WallState.Status(
                calendar = calendarStatus(data, week, labels, clock, zone, now, hasCalendarUrl),
                weather = weatherStatus(data, labels, clock, today),
                air = airAny?.let {
                    "AQI ${it.aqi} (${it.category.name}) on India's national scale, from 24-hour average PM2.5 and PM10. " +
                        "It's a model estimate for your area, so it can differ from the nearest pollution-board station."
                } ?: "No air quality data yet. It downloads every hour along with the weather.",
                battery = battery?.let { "${it.percent}%, ${it.stateText.lowercase()}." } ?: "This tablet doesn't report a battery.",
                lastSync = lastSync,
                hasCalendarUrl = hasCalendarUrl,
            ),
        )
    }

    private fun meals(now: Long, clock: WallClock, settings: WallSettings, d: com.madroid.clockwall.data.MealData, plates: List<com.madroid.clockwall.model.Event>): MealView {
        if (!settings.mealsOnWall) return MealView(d, plates)
        val M = com.madroid.clockwall.meals.Meals
        val names = settings.people.map { it.name }
        val today = clock.parts(now).date
        val start = M.weekStart(today, settings.mealsMondayFirst)
        val weeks = M.week(start, d.entries, plates, names, clock) + M.week(start.plus(kotlinx.datetime.DatePeriod(days = 7)), d.entries, plates, names, clock)
        val i = start.daysUntil(today)
        val p = clock.parts(now)
        val next = M.next(p.hour * 60 + p.minute, weeks[i], weeks[i + 1], settings.mealSlots)
        return MealView(d, plates, next, nextIsTomorrow = next != null && p.hour >= 21)
    }

    private fun health(
        now: Long, clock: WallClock, settings: WallSettings, d: com.madroid.clockwall.data.HealthData,
        pills: List<com.madroid.clockwall.model.Event>, alert: Boolean,
    ): HealthView {
        val H = com.madroid.clockwall.health.Health
        val names = settings.people.map { it.name }
        val today = clock.midnight(now)
        val doses = H.dosesOn(today, d.medicines, pills, names, clock).map { DoseUi(it, H.status(it, d.ticks, now), d.ticks[it.key]) }
        // The next day with a dose, up to a week ahead ([pills] covers the week from today's midnight).
        var later: com.madroid.clockwall.health.Dose? = null
        var day = today
        for (i in 1..7) {
            day = clock.midnight(day + 36 * 3_600_000L)
            later = H.dosesOn(day, d.medicines, pills, names, clock).firstOrNull()
            if (later != null) break
        }
        // Each calendar medicine once, as its next dose still to take (or today's, while it's due).
        val calendar = pills.mapNotNull { H.fromEvent(it, names) }
            .filter { it.time + H.DUE_FOR_MS > now && d.ticks[it.key] == null }
            .sortedBy { it.time }.distinctBy { it.who.lowercase() to it.name.lowercase() }
        return HealthView(
            today = doses, later = later, calendar = calendar, medicines = d.medicines, ticks = d.ticks,
            alert = alert && doses.any { it.status == com.madroid.clockwall.health.DoseStatus.DUE },
        )
    }

    private fun updatedText(t: Long, labels: Labels, clock: WallClock, today: Long): String {
        val p = clock.parts(t)
        return "Updated " + (if (clock.midnight(t) == today) "" else "${p.day} ${Labels.MONTHS[p.month.ordinal].take(3)}, ") + labels.time(t)
    }

    private fun calendarStatus(d: WallData, week: Week, labels: Labels, clock: WallClock, zone: TimeZone, now: Long, hasUrl: Boolean): String {
        val u = d.calendarUpdated ?: d.personUpdated.values.maxOrNull()
        if ((d.ics == null && d.personIcs.isEmpty()) || u == null) {
            return if (hasUrl) "No calendar yet. It downloads within a few minutes, or tap Update now."
            else "No calendar yet. Add your secret iCal address below."
        }
        val n = week.upcoming.size
        val offsetMin = (zone.offsetAtMs(now) / 60_000).toInt()
        val sign = if (offsetMin < 0) "-" else "+"
        val abs = kotlin.math.abs(offsetMin)
        val tz = "UTC$sign${labels.pad(abs / 60)}:${labels.pad(abs % 60)}"
        val files = if (d.personIcs.isEmpty()) "the calendar file" else "the calendar files"
        return "$n ${if (n == 1) "event" else "events"} in the next 7 days, out of ${d.fileEvents} in $files. " +
            updatedText(u, labels, clock, week.today) + ". Tablet time zone: $tz."
    }

    private fun weatherStatus(d: WallData, labels: Labels, clock: WallClock, today: Long): String {
        val w = d.weather ?: return "No weather yet. Set your location, and it downloads along with the calendar."
        val u = w.updated ?: return "No weather yet."
        return (if (w.place.isNotEmpty()) w.place + ". " else "") + updatedText(u, labels, clock, today) + ". Weather data by Open-Meteo.com."
    }

    private fun TimeZone.offsetAtMs(t: Long): Long {
        val c = WallClock(this)
        val p = c.parts(t)
        return WallClock.utcMs(p.year, p.month.ordinal, p.day, p.hour, p.minute, p.second) - (t / 1000) * 1000
    }
}
