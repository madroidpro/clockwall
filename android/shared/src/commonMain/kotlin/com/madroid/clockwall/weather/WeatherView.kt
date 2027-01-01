package com.madroid.clockwall.weather

import com.madroid.clockwall.air.AirQuality
import com.madroid.clockwall.events.Labels
import com.madroid.clockwall.model.WallClock
import com.madroid.clockwall.model.jsRound

/**
 * Everything the weather view shows (the "After tapping the weather" design):
 * now, a row of detail tiles, the next hours and the week.
 */
data class WeatherView(
    val place: String,
    val updatedText: String?,
    val now: Weather.Now?,
    val nowLine: String,
    val air: AirQuality?,
    val tiles: List<Tile>,
    val hours: List<Hour>,
    val days: List<Day>,
) {
    data class Tile(val label: String, val value: String)
    data class Hour(val label: String, val icon: String, val temp: Int?, val rainChance: Int?)
    data class Day(val label: String, val icon: String, val max: Int?, val min: Int?, val rainChance: Int?)

    companion object {
        /** Rain chances under this aren't shown, as in the web version's week strip. */
        private const val RAIN_SHOWN = 20

        fun build(w: WeatherData?, air: AirQuality?, now: Long, clock: WallClock, labels: Labels): WeatherView? {
            val f = w?.forecast ?: return null
            val today = clock.midnight(now)
            val cur = Weather.current(w, now)
            val c = f.current
            val nowLine = when {
                cur == null -> ""
                c?.isDay == 0 -> cur.text + " tonight"
                else -> cur.text
            }

            // Today's row in the daily forecast
            val daily = f.daily
            var di = -1
            daily?.time?.forEachIndexed { i, t -> if (di < 0 && clock.stamp(t) == today) di = i }

            val tiles = mutableListOf<Tile>()
            if (cur != null && c != null) {
                c.feelsLike?.let { tiles += Tile("Feels like", "${jsRound(it).toInt()}°") }
                c.humidity?.let { tiles += Tile("Humidity", "${jsRound(it).toInt()}%") }
                c.windSpeed?.let { tiles += Tile("Wind", "${jsRound(it).toInt()} km/h" + (c.windDirection?.let { d -> " " + compass(d) } ?: "")) }
            }
            if (di >= 0) {
                daily!!.uvMax?.getOrNull(di)?.let { tiles += Tile("UV today", "${jsRound(it).toInt()} · ${uvWord(it)}") }
                daily.rainChance?.getOrNull(di)?.let { tiles += Tile("Rain today", "${jsRound(it).toInt()}%") }
            }
            sunTile(f, now, clock, labels)?.let { tiles += it }

            // The next 8 hours, starting with the coming hour
            val hours = mutableListOf<Hour>()
            val h = f.hourly
            val times = h?.time
            if (times != null) {
                var start = -1
                for (i in times.indices) {
                    val t = clock.isoLocal(times[i]) ?: continue
                    if (t > now) { start = i; break }
                }
                if (start >= 0) {
                    for (i in start until minOf(times.size, start + 8)) {
                        val t = clock.isoLocal(times[i]) ?: continue
                        val rain = h.precipitationProbability?.getOrNull(i)?.let { jsRound(it).toInt() }
                        hours += Hour(
                            label = labels.hour(t),
                            icon = Weather.wmo(h.weatherCode?.getOrNull(i), h.isDay?.getOrNull(i)).icon,
                            temp = h.temperature?.getOrNull(i)?.let { jsRound(it).toInt() },
                            rainChance = rain?.takeIf { it >= RAIN_SHOWN },
                        )
                    }
                }
            }

            // The week, from today
            val days = mutableListOf<Day>()
            if (daily?.time != null && di >= 0) {
                for (i in di until minOf(daily.time.size, di + 7)) {
                    val t = clock.stamp(daily.time[i]) ?: continue
                    val rain = daily.rainChance?.getOrNull(i)?.let { jsRound(it).toInt() }
                    days += Day(
                        label = if (i == di) "Today" else Labels.DAYS[clock.weekday(t)].take(3),
                        icon = Weather.wmo(daily.weatherCode?.getOrNull(i), 1).icon,
                        max = daily.max?.getOrNull(i)?.let { jsRound(it).toInt() },
                        min = daily.min?.getOrNull(i)?.let { jsRound(it).toInt() },
                        rainChance = rain?.takeIf { it >= RAIN_SHOWN },
                    )
                }
            }

            val updated = w.updated?.let {
                "Updated " + (if (clock.midnight(it) == today) "" else labels.longDay(it, today) + ", ") + labels.time(it)
            }
            return WeatherView(w.place, updated, cur, nowLine, air, tiles, hours, days)
        }

        /** The next two of sunrise and sunset, in the order they come: "Sunset · Sunrise", "6:05 · 6:38". */
        private fun sunTile(f: Forecast, now: Long, clock: WallClock, labels: Labels): Tile? {
            val d = f.daily ?: return null
            val events = mutableListOf<Pair<Long, String>>()
            d.sunrise?.forEach { s -> clock.isoLocal(s)?.let { events += it to "Sunrise" } }
            d.sunset?.forEach { s -> clock.isoLocal(s)?.let { events += it to "Sunset" } }
            val next = events.filter { it.first > now }.sortedBy { it.first }.take(2)
            if (next.size < 2) return null
            // Sunrise and sunset times read best without am/pm: "6:05 · 6:38"
            fun short(t: Long) = labels.time(t, full = true).replace(Regex(" (am|pm)$"), "")
            return Tile(next[0].second + " · " + next[1].second, short(next[0].first) + " · " + short(next[1].first))
        }

        fun compass(deg: Double): String {
            val names = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
            val i = jsRound(((deg % 360 + 360) % 360) / 45.0).toInt() % 8
            return names[i]
        }

        fun uvWord(uv: Double): String = when {
            uv < 3 -> "Low"
            uv < 6 -> "Moderate"
            uv < 8 -> "High"
            uv < 11 -> "Very high"
            else -> "Extreme"
        }
    }
}
