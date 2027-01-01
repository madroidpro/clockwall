package io.github.madroidpro.clockwall.sky

import io.github.madroidpro.clockwall.model.Layout
import io.github.madroidpro.clockwall.model.Location
import io.github.madroidpro.clockwall.model.WallClock
import io.github.madroidpro.clockwall.model.jsRound
import io.github.madroidpro.clockwall.weather.WeatherData
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Instant

/** Sunrise and sunset as local hours, e.g. 6.5 = 6:30 am. */
data class SunHours(val sunrise: Double, val sunset: Double)

/** An RGB colour. */
data class Rgb(val r: Int, val g: Int, val b: Int) {
    val hex: String get() = "#" + ((1 shl 24) + (r shl 16) + (g shl 8) + b).toString(16).substring(1)

    companion object {
        fun of(hex: String) = Rgb(hex.substring(1, 3).toInt(16), hex.substring(3, 5).toInt(16), hex.substring(5, 7).toInt(16))
    }
}

/**
 * How the sky looks right now, as `lightState()` in the web version.
 * [x] and [y] place the sun or moon on the 1366×768 reference screen; [xFraction] and
 * [yFraction] are the same point as fractions of the screen, for any screen size.
 */
data class LightState(
    val top: Rgb,
    val bottom: Rgb,
    val light: Double,
    val warm: Double,
    val stars: Double,
    val day: Double,
    val isSun: Boolean,
    val p: Double,
    val x: Int,
    val y: Int,
    val xFraction: Double,
    val yFraction: Double,
    val sunColor: Rgb,
) {
    /** A scene colour as it looks in this light, as `tone()` in the web version. */
    fun tone(hex: String): Rgb {
        val c = Sky.mix(Rgb(6, 10, 20), Rgb.of(hex), 0.25 + 0.75 * light)
        return Sky.mix(c, Rgb(150, 90, 60), warm * 0.18)
    }
}

object Sky {
    /** Typical for Bengaluru; the web version uses this until the forecast has sunrise and sunset. */
    val DEFAULT_SUN = SunHours(6.4, 18.2)

    /** Reference screen the web version's scenes are drawn on. */
    const val REF_W = 1366
    const val REF_H = 768

    private class Key(val base: Char, val offset: Double, val top: String, val bottom: String, val light: Double, val warm: Double)

    // Sky colours through the day, set relative to sunrise (r) and sunset (s), in hours:
    // sky top, sky bottom, how lit the land is (0 to 1), how warm the light is (0 to 1)
    private val SKY = listOf(
        Key('r', -1.0, "#0f1a3a", "#2c3c6d", 0.30, 0.0),
        Key('r', -0.3, "#3b4a7a", "#e99a7a", 0.55, 0.6),
        Key('r', 0.7, "#6f9cc8", "#f2d2a6", 0.80, 0.3),
        Key('r', 2.4, "#5b93cf", "#bfe0f0", 1.0, 0.0),
        Key('s', -2.5, "#5a90cc", "#c6e2ef", 1.0, 0.0),
        Key('s', -0.8, "#6c8fbf", "#f3c48c", 0.85, 0.55),
        Key('s', -0.1, "#4a4f86", "#ec8a5f", 0.62, 0.8),
        Key('s', 0.6, "#232c5c", "#7a5a86", 0.42, 0.3),
        Key('s', 1.4, "#0f1a3a", "#2c3c6d", 0.30, 0.0),
    )

    /**
     * Path of the sun and moon for each layout, as fractions of the screen: where it rises,
     * where it sets, and its highest point. Kept clear of the clock and panels.
     */
    val ARCS: Map<Layout, DoubleArray> = mapOf(
        Layout.A to doubleArrayOf(0.48, 0.94, 0.10), Layout.B to doubleArrayOf(0.54, 0.94, 0.10),
        Layout.C to doubleArrayOf(0.64, 0.95, 0.12), Layout.D to doubleArrayOf(0.40, 0.94, 0.10),
        Layout.E to doubleArrayOf(0.53, 0.94, 0.10), Layout.F to doubleArrayOf(0.47, 0.50, 0.12),
        Layout.G to doubleArrayOf(0.64, 0.95, 0.24), Layout.H to doubleArrayOf(0.60, 0.95, 0.12),
    )

    fun mix(a: Rgb, b: Rgb, t: Double) = Rgb(
        jsRound(a.r + (b.r - a.r) * t).toInt(), jsRound(a.g + (b.g - a.g) * t).toInt(), jsRound(a.b + (b.b - a.b) * t).toInt(),
    )

    private fun clamp01(v: Double) = if (v < 0) 0.0 else if (v > 1) 1.0 else v

    /**
     * Today's sunrise and sunset: from the forecast when it has today, otherwise worked out
     * offline from [location], otherwise [DEFAULT_SUN].
     */
    fun sunTimes(weather: WeatherData?, now: Long, clock: WallClock, location: Location? = null): SunHours {
        val daily = weather?.forecast?.daily
        val today = clock.midnight(now)
        val times = daily?.time
        if (daily != null && times != null && daily.sunrise != null && daily.sunset != null) {
            for (i in times.indices) {
                if (clock.stamp(times[i]) == today) {
                    val a = clock.isoLocal(daily.sunrise.getOrNull(i))
                    val b = clock.isoLocal(daily.sunset.getOrNull(i))
                    if (a != null && b != null) {
                        val pa = clock.parts(a)
                        val pb = clock.parts(b)
                        return SunHours(pa.hour + pa.minute / 60.0, pb.hour + pb.minute / 60.0)
                    }
                }
            }
        }
        if (location != null) computeSun(clock.parts(now).date, location, clock)?.let { return it }
        return DEFAULT_SUN
    }

    fun lightState(now: Long, clock: WallClock, sun: SunHours, layout: Layout): LightState {
        val p0 = clock.parts(now)
        val h = p0.hour + p0.minute / 60.0
        val keys = SKY.map { Triple((if (it.base == 'r') sun.sunrise else sun.sunset) + it.offset, it, 0) }
        var k0 = keys[0]
        var k1 = keys[0]
        var t = 0.0
        if (h > keys[0].first && h < keys.last().first) {
            for (i in 0 until keys.size - 1) {
                if (h >= keys[i].first && h <= keys[i + 1].first) {
                    k0 = keys[i]; k1 = keys[i + 1]; t = (h - k0.first) / (k1.first - k0.first); break
                }
            }
        }
        val a = k0.second
        val b = k1.second
        val light = a.light + (b.light - a.light) * t
        val warm = a.warm + (b.warm - a.warm) * t
        val arc = ARCS[layout] ?: ARCS.getValue(Layout.A)
        val isSun = h >= sun.sunrise - 0.35 && h <= sun.sunset + 0.35
        val p = clamp01(
            if (isSun) clamp01((h - sun.sunrise) / (sun.sunset - sun.sunrise))
            else ((h - sun.sunset + 24) % 24) / (24 - (sun.sunset - sun.sunrise)),   // the moon crosses the night sky
        )
        val xf = arc[0] + (arc[1] - arc[0]) * p
        val yf = 0.62 - sin(PI * p) * (0.62 - arc[2])
        return LightState(
            top = mix(Rgb.of(a.top), Rgb.of(b.top), t),
            bottom = mix(Rgb.of(a.bottom), Rgb.of(b.bottom), t),
            light = light,
            warm = warm,
            stars = clamp01((0.62 - light) / 0.3),
            day = clamp01((light - 0.4) / 0.6),
            isSun = isSun,
            p = p,
            x = jsRound(xf * REF_W).toInt(),
            y = jsRound(yf * REF_H).toInt(),
            xFraction = xf,
            yFraction = yf,
            sunColor = mix(Rgb.of("#fff6dc"), Rgb.of("#ffb36b"), clamp01(1 - sin(PI * p) * 2.2)),
        )
    }

    /** Phase of the moon, 0 = new, 0.5 = full, from a known new moon (6 Jan 2000). */
    fun moonPhase(now: Long): Double {
        val days = (now - WallClock.utcMs(2000, 0, 6, 18, 14, 0)) / 86_400_000.0
        val f = (days / 29.530588853) % 1
        return if (f < 0) f + 1 else f
    }

    /**
     * How to draw the lit part of the moon, as `moonSvg()` in the web version: an outer
     * half-circle, then an ellipse of half-width [innerRx] (times the radius) back to the top.
     * [visible] is false around a new moon, when only the faint disc shows.
     */
    data class MoonShape(val visible: Boolean, val waxing: Boolean, val innerRx: Double, val innerSweep: Int, val outerSweep: Int)

    fun moonShape(phase: Double): MoonShape {
        val k = cos(2 * PI * phase)
        val waxing = phase < 0.5
        val outer = if (waxing) 1 else 0
        val inner = if (waxing) (if (k > 0) 0 else 1) else (if (k > 0) 1 else 0)
        return MoonShape(phase > 0.02 && phase < 0.98, waxing, abs(k), inner, outer)
    }

    /**
     * Sunrise and sunset worked out offline (NOAA's simpler solar equations, good to a minute
     * or two), as local hours. Null where the sun doesn't rise or set that day.
     */
    fun computeSun(date: LocalDate, loc: Location, clock: WallClock): SunHours? {
        val midnight = date.atStartOfDayIn(kotlinx.datetime.TimeZone.UTC).toEpochMilliseconds()
        val jd = midnight / 86_400_000.0 + 2440587.5 + 0.5          // Julian day at noon UTC
        val n = jd - 2451545.0 + 0.0008
        val jStar = n - loc.longitude / 360.0
        val m = (357.5291 + 0.98560028 * jStar) % 360
        val mr = m * PI / 180
        val c = 1.9148 * sin(mr) + 0.02 * sin(2 * mr) + 0.0003 * sin(3 * mr)
        val lambda = ((m + c + 180 + 102.9372) % 360) * PI / 180
        val jTransit = 2451545.0 + jStar + 0.0053 * sin(mr) - 0.0069 * sin(2 * lambda)
        val decl = asin(sin(lambda) * sin(23.4397 * PI / 180))
        val lat = loc.latitude * PI / 180
        val cosW = (sin(-0.833 * PI / 180) - sin(lat) * sin(decl)) / (cos(lat) * cos(decl))
        if (cosW < -1 || cosW > 1) return null
        val w = acos(cosW) * 180 / PI
        fun localHours(j: Double): Double {
            val ms = ((j - 2440587.5) * 86_400_000.0).toLong()
            val p = Instant.fromEpochMilliseconds(ms).toLocalDateTime(clock.zone)
            return p.hour + p.minute / 60.0
        }
        return SunHours(localHours(jTransit - w / 360), localHours(jTransit + w / 360))
    }

    /** Whether night mode is on at hour [h]: from [from] up to [to], across midnight if needed. */
    fun isNight(h: Int, enabled: Boolean, from: Int, to: Int, preview: Boolean = false): Boolean {
        if (preview) return true
        if (!enabled || from == to) return false
        return if (from < to) h in from until to else (h >= from || h < to)
    }
}
