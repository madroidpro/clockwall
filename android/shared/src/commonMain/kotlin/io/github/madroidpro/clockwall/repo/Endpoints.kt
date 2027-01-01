package io.github.madroidpro.clockwall.repo

import io.github.madroidpro.clockwall.model.Location
import io.ktor.http.URLProtocol
import io.ktor.http.Url

/**
 * The only places the app talks to. Every request, including each redirect, is checked
 * against this list before it is sent: outbound HTTPS to these hosts only.
 */
object Endpoints {
    const val CALENDAR_HOST = "calendar.google.com"
    const val WEATHER_HOST = "api.open-meteo.com"
    const val AIR_HOST = "air-quality-api.open-meteo.com"
    val ALLOWED_HOSTS = setOf(CALENDAR_HOST, WEATHER_HOST, AIR_HOST)

    /** True for an https:// address on an allowed host, on the default port, with no user info. */
    fun isAllowed(url: String): Boolean {
        val u = runCatching { Url(url) }.getOrNull() ?: return false
        return u.protocol == URLProtocol.HTTPS &&
            u.host.lowercase() in ALLOWED_HOSTS &&
            u.specifiedPort.let { it == 0 || it == 443 } &&
            u.user == null && u.password == null
    }

    /** A Google Calendar secret iCal address: https://calendar.google.com/calendar/ical/…/….ics */
    fun isCalendarUrl(url: String): Boolean {
        val t = url.trim()
        if (!isAllowed(t)) return false
        val u = Url(t)
        return u.host.lowercase() == CALENDAR_HOST && u.encodedPath.startsWith("/calendar/ical/") && u.encodedPath.endsWith(".ics")
    }

    /** The same forecast query as update-calendar.ps1. */
    fun weatherUrl(loc: Location): String =
        "https://$WEATHER_HOST/v1/forecast?latitude=${coord(loc.latitude)}&longitude=${coord(loc.longitude)}" +
            "&current=temperature_2m,weather_code,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset" +
            "&hourly=precipitation_probability,precipitation" +
            "&timezone=auto&forecast_days=7"

    /** The same air-quality query as update-calendar.ps1: hourly PM2.5 and PM10, yesterday and today. */
    fun airUrl(loc: Location): String =
        "https://$AIR_HOST/v1/air-quality?latitude=${coord(loc.latitude)}&longitude=${coord(loc.longitude)}" +
            "&hourly=pm2_5,pm10&past_days=1&forecast_days=1&timezone=auto"

    /** Coordinates to 4 decimal places (about 11 m), which is plenty for a forecast. */
    private fun coord(v: Double): String {
        val scaled = kotlin.math.round(v * 10_000).toLong()
        val sign = if (scaled < 0) "-" else ""
        val a = kotlin.math.abs(scaled)
        val frac = (a % 10_000).toString().padStart(4, '0').trimEnd('0')
        return sign + (a / 10_000) + if (frac.isEmpty()) "" else ".$frac"
    }
}
