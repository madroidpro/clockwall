package com.madroid.clockwall.weather

import com.madroid.clockwall.model.HOUR_MS
import com.madroid.clockwall.model.WallClock
import com.madroid.clockwall.model.jsRound
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The Open-Meteo forecast, with the fields the updater asks for. Any value may be missing. */
@Serializable
data class Forecast(
    val current: Current? = null,
    val hourly: Hourly? = null,
    val daily: Daily? = null,
) {
    @Serializable
    data class Current(
        @SerialName("temperature_2m") val temperature: Double? = null,
        @SerialName("weather_code") val weatherCode: Int? = null,
        @SerialName("is_day") val isDay: Int? = null,
        // Android only, for the weather view; the Windows updater doesn't ask for these
        @SerialName("apparent_temperature") val feelsLike: Double? = null,
        @SerialName("relative_humidity_2m") val humidity: Double? = null,
        @SerialName("wind_speed_10m") val windSpeed: Double? = null,
        @SerialName("wind_direction_10m") val windDirection: Double? = null,
    )

    @Serializable
    data class Hourly(
        val time: List<String?>? = null,
        @SerialName("precipitation_probability") val precipitationProbability: List<Double?>? = null,
        val precipitation: List<Double?>? = null,
        // Android only, for the weather view
        @SerialName("temperature_2m") val temperature: List<Double?>? = null,
        @SerialName("weather_code") val weatherCode: List<Int?>? = null,
        @SerialName("is_day") val isDay: List<Int?>? = null,
    )

    @Serializable
    data class Daily(
        val time: List<String?>? = null,
        @SerialName("weather_code") val weatherCode: List<Int?>? = null,
        @SerialName("temperature_2m_max") val max: List<Double?>? = null,
        @SerialName("temperature_2m_min") val min: List<Double?>? = null,
        @SerialName("precipitation_probability_max") val rainChance: List<Double?>? = null,
        val sunrise: List<String?>? = null,
        val sunset: List<String?>? = null,
        @SerialName("uv_index_max") val uvMax: List<Double?>? = null,
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = false }

        /** Reads a forecast, or null if the text isn't one. */
        fun parse(text: String?): Forecast? = text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

/** A downloaded forecast and when it was downloaded (epoch ms). */
data class WeatherData(val forecast: Forecast, val updated: Long?, val place: String = "")

/** Icon name and words for a WMO weather code. */
data class WeatherLook(val icon: String, val text: String)

object Weather {
    /** The current conditions are shown only while the download is under 3 hours old. */
    const val SHOW_MAX_MS = 3 * HOUR_MS

    /** Icon and words for a WMO weather code, as `wmo()` in the web version. */
    fun wmo(code: Int?, isDay: Int?): WeatherLook {
        val c = code ?: return WeatherLook("cloud", "")
        val sunOrMoon = if (isDay == 0) "moon" else "sun"
        return when {
            c == 0 -> WeatherLook(sunOrMoon, "Clear")
            c == 1 -> WeatherLook(sunOrMoon, "Mostly clear")
            c == 2 -> WeatherLook("partly", "Partly cloudy")
            c == 3 -> WeatherLook("cloud", "Cloudy")
            c == 45 || c == 48 -> WeatherLook("fog", "Fog")
            c in 51..57 -> WeatherLook("rain", "Drizzle")
            c == 65 -> WeatherLook("rain", "Heavy rain")
            c in 61..67 -> WeatherLook("rain", "Rain")
            c in 71..77 -> WeatherLook("snow", "Snow")
            c in 80..82 -> WeatherLook("rain", "Showers")
            c == 85 || c == 86 -> WeatherLook("snow", "Snow showers")
            c >= 95 -> WeatherLook("storm", "Thunderstorm")
            else -> WeatherLook("cloud", "")
        }
    }

    /** Now: temperature (rounded), icon and words. */
    data class Now(val temp: Int, val icon: String, val text: String)

    fun current(w: WeatherData?, now: Long): Now? {
        val c = w?.forecast?.current ?: return null
        val upd = w.updated ?: return null
        if (now - upd >= SHOW_MAX_MS) return null
        val look = wmo(c.weatherCode, c.isDay)
        return Now(jsRound(c.temperature ?: 0.0).toInt(), look.icon, look.text)
    }

    /**
     * The rain alert for the next 12 hours, as `rainAlert()` in the web version:
     * "Rain likely now", "Rain likely 3 – 6 pm (75%)", "Rain likely around 11 am (50%)",
     * "Rain possible around 8 pm (35%)", or null.
     */
    fun rainAlert(w: WeatherData?, now: Long, clock: WallClock, hourText: (Long) -> String): String? {
        val h = w?.forecast?.hourly ?: return null
        val times = h.time ?: return null
        val prob = h.precipitationProbability ?: return null
        val upd = w.updated
        if (upd == null || now - upd > SHOW_MAX_MS) return null
        fun pr(i: Int): Double = prob.getOrNull(i) ?: 0.0
        var start = -1
        for (i in times.indices) {
            val t = clock.isoLocal(times[i])
            if (t != null && t + HOUR_MS > now) { start = i; break }
        }
        if (start < 0) return null
        val end = minOf(times.size, start + 12)
        var best = -1.0
        var first = -1
        var last = -1
        for (i in start until end) {
            val p = pr(i)
            if (p > best) best = p
            if (p >= 50) { if (first < 0) first = i; last = i }
        }
        val rainNow = pr(start) >= 50 || (h.precipitation != null && (h.precipitation.getOrNull(start) ?: 0.0) >= 0.3)
        if (rainNow) return "Rain likely now"
        if (first >= 0) {
            val a = clock.isoLocal(times[first])!!
            val b = clock.isoLocal(times[last])!!
            var pmax = 0.0
            for (i in first..last) pmax = maxOf(pmax, pr(i))
            val pct = jsRound(pmax).toInt()
            if (last > first) {
                val bEnd = b + HOUR_MS
                val sameHalf = (clock.parts(a).hour < 12) == (clock.parts(bEnd).hour < 12)
                val from = if (sameHalf) hourText(a).replace(AM_PM, "") else hourText(a)
                return "Rain likely $from \u2013 ${hourText(bEnd)} ($pct%)"
            }
            return "Rain likely around ${hourText(a)} ($pct%)"
        }
        if (best >= 30) {
            var i = start
            while (i < end) { if (pr(i) == best) break; i++ }
            return "Rain possible around ${hourText(clock.isoLocal(times[i])!!)} (${jsRound(best).toInt()}%)"
        }
        return null
    }

    /** The shorter wording used on the big layouts. */
    fun shortRain(s: String?): String? = s?.replace("Rain likely now", "Raining now")
        ?.replaceFirst(Regex("^Rain (likely|possible) "), "Rain ")
        ?.replaceFirst(Regex(" \\(\\d+%\\)$"), "")

    private val AM_PM = Regex(" (am|pm)$")
}
