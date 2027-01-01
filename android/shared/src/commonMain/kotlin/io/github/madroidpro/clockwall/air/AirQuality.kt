package io.github.madroidpro.clockwall.air

import io.github.madroidpro.clockwall.model.HOUR_MS
import io.github.madroidpro.clockwall.model.WallClock
import io.github.madroidpro.clockwall.model.jsRound
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The Open-Meteo air-quality download: hourly PM2.5 and PM10, yesterday and today. */
@Serializable
data class AirData(val hourly: Hourly? = null) {
    @Serializable
    data class Hourly(
        val time: List<String?>? = null,
        @SerialName("pm2_5") val pm25: List<Double?>? = null,
        @SerialName("pm10") val pm10: List<Double?>? = null,
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String?): AirData? = text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

/** A band of India's national AQI scale. */
data class AqCategory(val max: Int, val name: String, val color: String)

data class AirQuality(val aqi: Int, val category: AqCategory, val pm25: Double?, val pm10: Double?)

/**
 * Air quality on India's national AQI scale (CPCB), as `airQuality()` in the web version.
 * Sub-index from 24-hour average PM2.5 and PM10; the AQI is the higher of the two.
 */
object Aqi {
    /** Readings older than this aren't shown. */
    const val SHOW_MAX_MS = 6 * HOUR_MS

    private val PM25 = doubleArrayOf(0.0, 30.0, 60.0, 90.0, 120.0, 250.0, 380.0)
    private val PM10 = doubleArrayOf(0.0, 50.0, 100.0, 250.0, 350.0, 430.0, 510.0)
    private val IDX = doubleArrayOf(0.0, 50.0, 100.0, 200.0, 300.0, 400.0, 500.0)

    val CATEGORIES = listOf(
        AqCategory(50, "Good", "#3fa34d"),
        AqCategory(100, "Satisfactory", "#9ccc3c"),
        AqCategory(200, "Moderate", "#f2c230"),
        AqCategory(300, "Poor", "#f08a24"),
        AqCategory(400, "Very poor", "#e2442f"),
        AqCategory(9999, "Severe", "#a8323a"),
    )

    fun subIndex(c: Double, bp: DoubleArray): Double {
        for (i in 1 until bp.size) {
            if (c <= bp[i]) return IDX[i - 1] + (c - bp[i - 1]) * (IDX[i] - IDX[i - 1]) / (bp[i] - bp[i - 1])
        }
        return 500.0
    }

    fun of(air: AirData?, updated: Long?, now: Long, clock: WallClock): AirQuality? {
        val h = air?.hourly ?: return null
        val times = h.time ?: return null
        if (updated == null || now - updated > SHOW_MAX_MS) return null
        var cur = -1
        for (i in times.indices) {
            val t = clock.isoLocal(times[i])
            if (t != null && t <= now) cur = i
        }
        if (cur < 0) return null
        fun avg(list: List<Double?>?): Double? {
            if (list == null) return null
            var sum = 0.0
            var n = 0
            for (j in maxOf(0, cur - 23)..cur) list.getOrNull(j)?.let { sum += it; n++ }
            return if (n >= 16) sum / n else null
        }
        val p25 = avg(h.pm25)
        val p10 = avg(h.pm10)
        if (p25 == null && p10 == null) return null
        val aqi = jsRound(maxOf(p25?.let { subIndex(it, PM25) } ?: 0.0, p10?.let { subIndex(it, PM10) } ?: 0.0)).toInt()
        val cat = CATEGORIES.firstOrNull { aqi <= it.max } ?: CATEGORIES.last()
        return AirQuality(minOf(aqi, 500), cat, p25, p10)
    }
}
