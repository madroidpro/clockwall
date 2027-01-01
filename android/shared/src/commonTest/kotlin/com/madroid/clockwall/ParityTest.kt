package com.madroid.clockwall

import com.madroid.clockwall.air.AirData
import com.madroid.clockwall.air.Aqi
import com.madroid.clockwall.battery.BatteryLeft
import com.madroid.clockwall.people.People
import com.madroid.clockwall.events.Month
import com.madroid.clockwall.events.CalendarSource
import com.madroid.clockwall.events.CalendarData
import com.madroid.clockwall.events.Countdowns
import com.madroid.clockwall.events.Labels
import com.madroid.clockwall.events.Week
import com.madroid.clockwall.model.CountdownMode
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.model.WallClock
import com.madroid.clockwall.sky.Sky
import com.madroid.clockwall.todo.Todo
import com.madroid.clockwall.weather.Forecast
import com.madroid.clockwall.weather.Weather
import com.madroid.clockwall.weather.WeatherData
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.fail

/**
 * Runs the cases in parity/cases.json through the Kotlin port and checks the results
 * match what the web version (ClockWall/clock-wall.html) gives for the same cases.
 * The web results are in parity/expected/, written by tools/web-parity/golden.js.
 */
class ParityTest {
    private val cases = Json.parseToJsonElement(fixture("cases.json")).jsonObject

    @Test
    fun kotlinPortMatchesTheWebVersion() {
        val problems = mutableListOf<String>()
        for (tzName in cases.getValue("timeZones").jsonArray.map { it.jsonPrimitive.content }) {
            val expected = Json.parseToJsonElement(fixture("expected/" + tzName.replace("/", "_") + ".json")).jsonObject
            val actual = runZone(tzName)
            compare(tzName, expected, actual, problems)
        }
        if (problems.isNotEmpty()) {
            fail("${problems.size} differences from the web version:\n" + problems.take(40).joinToString("\n"))
        }
    }

    private fun str(o: JsonObject, k: String): String? = o[k]?.let { if (it is JsonNull) null else it.jsonPrimitive.content }

    private fun runZone(tzName: String): JsonObject {
        val clock = WallClock(TimeZoneContext.System.get(tzName))
        fun local(s: String): Long {
            val d = LocalDateTime.parse(s)
            return clock.ms(d.year, d.month.ordinal, d.day, d.hour, d.minute)
        }
        fun weather(file: String?, updated: String?) =
            file?.let { WeatherData(Forecast.parse(fixture(it))!!, clock.stamp(updated)) }

        return buildJsonObject {
            put("timeZone", tzName)

            put("calendar", buildJsonObject {
                for (c in cases.getValue("calendar").jsonArray.map { it.jsonObject }) {
                    val now = local(str(c, "now")!!)
                    val wx = weather(str(c, "weather"), str(c, "weatherUpdated"))
                    val hasAir = c.getValue("air").jsonPrimitive.boolean
                    val cal = CalendarData.from(fixture(str(c, "ics")!!), now, clock)
                    put(str(c, "id")!!, buildJsonObject {
                        put("months", months(CalendarSource(fixture(str(c, "ics")!!)), now, clock))
                        putJsonArray("events") { cal.events.forEach { add(arr(it.title, it.start, it.end, it.allDay, it.marked)) } }
                        putJsonArray("todo") { cal.todoEvents.forEach { add(arr(it.title, it.start, it.end, it.desc)) } }
                        putJsonArray("countdownPool") { cal.countdownEvents.forEach { add(arr(it.title, it.start, it.allDay, it.marked)) } }
                        for (h24 in listOf(false, true)) {
                            val labels = Labels(clock, h24)
                            val wk = Week.build(cal.events, wx, hasAir, showWeather = true, now = now, clock = clock)
                            val nx = wk.nextEvent()
                            put(if (h24) "h24" else "h12", buildJsonObject {
                                put("today", wk.today)
                                putJsonArray("up") { wk.upcoming.forEach { add(JsonPrimitive(it.title)) } }
                                putJsonArray("days") {
                                    wk.days.forEach { d ->
                                        add(buildJsonObject {
                                            put("start", d.start)
                                            put("label", labels.day(d.start, wk.today))
                                            put("short", labels.shortDay(d.start, wk.today))
                                            put("long", labels.longDay(d.start, wk.today))
                                            putJsonArray("events") { d.events.forEach { add(arr(it.title, labels.whenText(it, wk.now), labels.range(it))) } }
                                            put("wx", d.weather?.let { arr(it.code, it.max, it.min, it.rainChance) } ?: JsonNull)
                                        })
                                    }
                                }
                                put("cur", wk.current?.let { arr(it.temp, it.icon, it.text) } ?: JsonNull)
                                put("hasWx", wk.hasWeather)
                                put("next", nx?.let { arr(it.title, wk.nextKicker(it, labels), labels.range(it), labels.whenText(it, wk.now)) } ?: JsonNull)
                            })
                        }
                        val today = clock.midnight(now)
                        put("countdowns", buildJsonObject {
                            for (mode in CountdownMode.entries) {
                                val first = Countdowns.first(cal.countdownEvents, today, mode, clock)
                                put(mode.key, buildJsonObject {
                                    put("first", first?.let { arr(it.title, Countdowns.text(it, today, clock)) } ?: JsonNull)
                                    put("chips", buildJsonObject {
                                        for ((lay, max) in listOf("a" to 2, "d" to 1)) {
                                            val chips = Countdowns.chips(cal.countdownEvents, today, mode, max, clock)
                                            putJsonArray(lay) { chips.forEach { add(arr(it.big, it.unit, it.event.title, it.whenText)) } }
                                            put(lay + "Shown", chips.isNotEmpty())
                                        }
                                    })
                                })
                            }
                        })
                    })
                }
            })

            put("todo", buildJsonObject {
                for (c in cases.getValue("todo").jsonArray.map { it.jsonObject }) {
                    val now = local(str(c, "now")!!)
                    val cal = CalendarData.from(fixture(str(c, "ics")!!), now, clock)
                    val ticks = c.getValue("ticks").jsonObject.mapValues { local(it.value.jsonPrimitive.content) }
                    val st = Todo.state(cal.todoEvents, ticks, now, c.getValue("showTodos").jsonPrimitive.boolean)
                    put(str(c, "id")!!, buildJsonObject {
                        putJsonArray("open") { st.open.forEach { add(arr(it.text, it.key)) } }
                        putJsonArray("done") { st.done.forEach { add(arr(it.text, it.key, it.tickedAt)) } }
                        put("show", st.show)
                        put("label", st.label)
                        putJsonArray("ticksAfter") { st.ticks.keys.sorted().forEach { add(arr(it, st.ticks.getValue(it))) } }
                    })
                }
            })

            putJsonArray("todoItems") {
                cases.getValue("todoItems").jsonArray.forEach { s ->
                    add(buildJsonArray { Todo.items(s.jsonPrimitive.content).forEach { add(JsonPrimitive(it)) } })
                }
            }

            put("rain", buildJsonObject {
                val forecast = Forecast.parse(fixture("weather.json"))!!
                for (c in cases.getValue("rain").jsonArray.map { it.jsonObject }) {
                    val now = local(str(c, "now")!!)
                    val w = WeatherData(forecast, clock.stamp(str(c, "updated")))
                    put(str(c, "id")!!, buildJsonObject {
                        for (h24 in listOf(false, true)) {
                            val labels = Labels(clock, h24)
                            val a = Weather.rainAlert(w, now, clock, labels::hour)
                            put(if (h24) "h24" else "h12", arr(a, Weather.shortRain(a)))
                        }
                    })
                }
            })

            put("air", buildJsonObject {
                for (c in cases.getValue("air").jsonArray.map { it.jsonObject }) {
                    val now = local(str(c, "now")!!)
                    val q = Aqi.of(AirData.parse(fixture(str(c, "file")!!)), clock.stamp(str(c, "updated")), now, clock)
                    put(str(c, "id")!!, q?.let { arr(it.aqi, it.category.name, it.category.color, it.pm25, it.pm10) } ?: JsonNull)
                }
            })

            put("light", buildJsonObject {
                for (c in cases.getValue("light").jsonArray.map { it.jsonObject }) {
                    val now = local(str(c, "now")!!)
                    val w = weather(str(c, "weather"), null)
                    val sun = Sky.sunTimes(w, now, clock)   // no location: the web version's fixed fallback
                    put(str(c, "id")!!, buildJsonObject {
                        put("sun", arr(sun.sunrise, sun.sunset))
                        put("moon", Sky.moonPhase(now))
                        put("layouts", buildJsonObject {
                            for (lay in Layout.entries) {
                                val s = Sky.lightState(now, clock, sun, lay)
                                put(lay.letter.toString(), arr(s.x, s.y))
                            }
                        })
                        val s = Sky.lightState(now, clock, sun, Layout.A)
                        put("state", arr(s.top.hex, s.bottom.hex, s.light, s.warm, s.stars, s.day, s.isSun, s.p, s.sunColor.hex))
                    })
                }
            })

            putJsonArray("wmo") {
                for (code in -1..100) for (d in listOf(0, 1, null)) {
                    val w = Weather.wmo(code, d)
                    add(arr(code, d, w.icon, w.text))
                }
            }

            put("night", buildJsonObject {
                for (pair in cases.getValue("night").jsonArray) {
                    val from = pair.jsonArray[0].jsonPrimitive.int
                    val to = pair.jsonArray[1].jsonPrimitive.int
                    put("$from-$to", buildJsonArray { for (h in 0 until 24) add(JsonPrimitive(Sky.isNight(h, true, from, to))) })
                }
            })

            put("people", buildJsonObject {
                val p = cases.getValue("people").jsonObject
                for (c in p.getValue("calendars").jsonArray.map { it.jsonObject }) {
                    val now = local(str(c, "now")!!)
                    val ppl = c.getValue("people").jsonArray.map { it.jsonObject }
                    val cal = CalendarData.from(
                        str(c, "family")?.let { fixture(it) }, ppl.map { o -> str(o, "ics")?.let { fixture(it) } },
                        ppl.map { str(it, "name")!! }, c.getValue("match").jsonPrimitive.boolean, now, clock,
                    )
                    fun who(e: com.madroid.clockwall.model.Event) = buildJsonArray { e.who.forEach { add(JsonPrimitive(it)) } }
                    val source = CalendarSource(
                        str(c, "family")?.let { fixture(it) }, ppl.map { o -> str(o, "ics")?.let { fixture(it) } },
                        ppl.map { str(it, "name")!! }, c.getValue("match").jsonPrimitive.boolean,
                    )
                    put(str(c, "id")!!, buildJsonObject {
                        put("months", months(source, now, clock))
                        putJsonArray("events") { (cal.todoEvents + cal.events).sortedWith(compareBy<com.madroid.clockwall.model.Event> { it.start }.thenBy { if (it.allDay) 0 else 1 })
                            .forEach { add(arr(it.title, it.start, it.end, it.allDay, it.marked, who(it))) } }
                        putJsonArray("countdownPool") { cal.countdownEvents.forEach { add(arr(it.title, it.start, it.marked, who(it))) } }
                    })
                }
                putJsonArray("colors") { p.getValue("colors").jsonArray.forEach { a -> add(buildJsonArray { People.colors(a.jsonArray.map { if (it is JsonNull) null else it.jsonPrimitive.content }).forEach { add(JsonPrimitive(it)) } }) } }
                putJsonArray("initials") { p.getValue("initials").jsonArray.forEach { add(JsonPrimitive(People.initial(if (it is JsonNull) null else it.jsonPrimitive.content))) } }
                putJsonArray("prefix") { p.getValue("prefix").jsonArray.forEach { x -> add(People.namePrefix(x.jsonArray[0].jsonPrimitive.content, x.jsonArray[1].jsonPrimitive.content)?.let { JsonPrimitive(it) } ?: JsonNull) } }
                putJsonArray("palette") { People.COLORS.forEach { add(arr(it.first, it.second)) }; add(arr("max", People.MAX.toString())) }
            })

            putJsonArray("battLeft") {
                for (m in cases.getValue("battLeft").jsonArray) { val n = m.jsonPrimitive.int; add(arr(n, BatteryLeft.text(n))) }
            }
        }
    }

    /** Last month, this month and next, as golden.js's months(). */
    private fun months(source: CalendarSource, now: Long, clock: WallClock): JsonArray = buildJsonArray {
        val p = clock.parts(now)
        val h12 = Labels(clock, false)
        val h24 = Labels(clock, true)
        for (k in -1..1) {
            val mo = Month.load(source, p.year, p.month.ordinal + k, clock)
            add(buildJsonObject {
                put("year", mo.year); put("month", mo.month0); put("weeks", mo.weeks); put("from", mo.from)
                putJsonArray("days") {
                    mo.days.filter { it.events.isNotEmpty() }.forEach { d ->
                        add(arr(d.start, d.inMonth, buildJsonArray {
                            d.events.forEach { e ->
                                add(arr(e.title, e.start, e.end, e.allDay, buildJsonArray { e.who.forEach { add(JsonPrimitive(it)) } }, h12.shortTime(e.start), h24.shortTime(e.start)))
                            }
                        }))
                    }
                }
            })
        }
    }

    private fun arr(vararg v: Any?): JsonArray = buildJsonArray {
        for (x in v) add(
            when (x) {
                null -> JsonNull
                is String -> JsonPrimitive(x)
                is Number -> JsonPrimitive(x)
                is Boolean -> JsonPrimitive(x)
                is JsonElement -> x
                else -> error("Can't put $x in JSON")
            },
        )
    }

    /** Deep comparison; numbers match within 1e-5, since the web results round decimals to 6 places. */
    private fun compare(path: String, e: JsonElement, a: JsonElement, out: MutableList<String>) {
        when {
            e is JsonObject && a is JsonObject -> {
                for (k in e.keys + a.keys) {
                    val ev = e[k]
                    val av = a[k]
                    if (ev == null || av == null) out += "$path.$k: expected ${ev ?: "(missing)"}, got ${av ?: "(missing)"}"
                    else compare("$path.$k", ev, av, out)
                }
            }
            e is JsonArray && a is JsonArray -> {
                if (e.size != a.size) out += "$path: expected ${e.size} items $e, got ${a.size} items $a"
                else for (i in e.indices) compare("$path[$i]", e[i], a[i], out)
            }
            e is JsonNull || a is JsonNull -> if (e != a) out += "$path: expected $e, got $a"
            e is JsonPrimitive && a is JsonPrimitive -> {
                val en = if (e.isString) null else e.doubleOrNull
                val an = if (a.isString) null else a.doubleOrNull
                val same = when {
                    en != null && an != null -> abs(en - an) <= 1e-5
                    e.booleanOrNull != null && !e.isString -> e.booleanOrNull == a.booleanOrNull && !a.isString
                    else -> e.isString == a.isString && e.content == a.content
                }
                if (!same) out += "$path: expected $e, got $a"
            }
            else -> out += "$path: expected $e, got $a"
        }
    }
}
