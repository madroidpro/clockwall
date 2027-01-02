package com.madroid.clockwall

import com.madroid.clockwall.model.Location
import com.madroid.clockwall.model.MINUTE_MS
import com.madroid.clockwall.repo.Endpoints
import com.madroid.clockwall.repo.InMemoryCache
import com.madroid.clockwall.repo.WallRepository
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RepositoryTest {
    // Made up: never a real secret address in tests.
    private val ical = "https://calendar.google.com/calendar/ical/wall.test%40example.com/private-00000000000000000000000000000000/basic.ics"
    private val bengaluru = Location(12.9716, 77.5946, "Bengaluru")
    private val calendarBody = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nSUMMARY:A\r\nEND:VEVENT\r\nBEGIN:VEVENT\r\nSUMMARY:B\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"

    private class Fake(val handler: suspend MockRequestHandleScope.(HttpRequestData) -> io.ktor.client.request.HttpResponseData) {
        val seen = mutableListOf<String>()
        val engine = MockEngine { req -> seen += req.url.toString(); handler(req) }
    }

    private fun MockRequestHandleScope.ok(req: HttpRequestData) = when (req.url.host) {
        Endpoints.CALENDAR_HOST -> respond(calendarBody)
        Endpoints.WEATHER_HOST -> respond("{\"daily\":{}}")
        Endpoints.AIR_HOST -> respond("{\"hourly\":{}}")
        else -> respond("", HttpStatusCode.NotFound)
    }

    private fun repo(fake: Fake, cache: InMemoryCache, clock: () -> Long, url: String? = ical, loc: Location? = bengaluru) =
        WallRepository(WallRepository.httpClient(fake.engine), cache, clock, { url }, { loc })

    @Test
    fun downloadsEverythingOnceThenOnlyWhenDue() = runTest {
        val fake = Fake { ok(it) }
        val cache = InMemoryCache()
        var now = 1_000_000_000_000L
        val r = repo(fake, cache, { now })

        val first = r.sync()
        assertEquals(3, fake.seen.size)
        assertEquals(setOf(WallRepository.CALENDAR, WallRepository.WEATHER, WallRepository.AIR), first.changed)
        assertTrue(first.lines.contains("Calendar: updated, 2 events in the file."))
        assertEquals(Endpoints.weatherUrl(bengaluru), fake.seen[1])

        now += 10 * MINUTE_MS
        r.sync()
        assertEquals(3, fake.seen.size, "nothing is due after 10 minutes")

        now += 4 * MINUTE_MS
        r.sync()
        assertEquals(5, fake.seen.size, "calendar and weather are due at 14 minutes, air quality isn't")

        r.sync(force = true)
        assertEquals(8, fake.seen.size, "Update now downloads all three")
    }

    @Test
    fun aFailedDownloadKeepsTheLastGoodCopyAndNeverMentionsTheAddress() = runTest {
        var fail = false
        val fake = Fake { if (fail) respond("nope", HttpStatusCode.Forbidden) else ok(it) }
        val cache = InMemoryCache()
        var now = 1_000_000_000_000L
        val r = repo(fake, cache, { now })
        r.sync()
        fail = true
        now += 60 * MINUTE_MS
        val report = r.sync()
        assertEquals(calendarBody, cache.read(WallRepository.CALENDAR)?.text)
        assertTrue(report.changed.isEmpty())
        assertTrue(report.lines.any { it.startsWith("Calendar: download failed, kept the previous one. The server answered 403.") })
        assertTrue(report.lines.none { it.contains("calendar.google.com") || it.contains("private-") })
    }

    @Test
    fun aPageThatIsNotACalendarIsNotSaved() = runTest {
        val fake = Fake { respond("<html>Sign in</html>") }
        val cache = InMemoryCache()
        val report = repo(fake, cache, { 0L }).sync()
        assertNull(cache.read(WallRepository.CALENDAR))
        assertNull(cache.read(WallRepository.WEATHER))
        assertTrue(report.lines.any { it.contains("didn't return a calendar") })
    }

    @Test
    fun redirectsAreFollowedOnlyToAllowedHosts() = runTest {
        val fake = Fake { req ->
            when {
                req.url.host == Endpoints.CALENDAR_HOST && req.url.encodedPath.endsWith("basic.ics") ->
                    respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/calendar/ical/moved/basic2.ics"))
                req.url.host == Endpoints.CALENDAR_HOST -> respond(calendarBody)
                req.url.host == Endpoints.WEATHER_HOST ->
                    respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://evil.example.com/steal"))
                else -> ok(req)
            }
        }
        val cache = InMemoryCache()
        val report = repo(fake, cache, { 0L }).sync()
        assertNotNull(cache.read(WallRepository.CALENDAR), "a redirect within calendar.google.com is fine")
        assertNull(cache.read(WallRepository.WEATHER))
        assertTrue(report.lines.any { it.startsWith("Weather: download failed") && it.contains("Blocked") })
        assertFalse(fake.seen.any { it.contains("evil.example.com") }, "the blocked host is never contacted")
    }

    @Test
    fun onlyGoogleCalendarSecretAddressesAreAccepted() = runTest {
        for (bad in listOf(
            "http://calendar.google.com/calendar/ical/x/basic.ics",
            "https://calendar.google.com.evil.example/calendar/ical/x/basic.ics",
            "https://outlook.live.com/owa/calendar/x/calendar.ics",
            "https://user:pw@calendar.google.com/calendar/ical/x/basic.ics",
            "https://calendar.google.com:8443/calendar/ical/x/basic.ics",
            "https://calendar.google.com/calendar/u/0/r",
        )) {
            val fake = Fake { ok(it) }
            val report = repo(fake, InMemoryCache(), { 0L }, url = bad, loc = null).sync()
            assertTrue(fake.seen.isEmpty(), "nothing is sent for $bad")
            assertTrue(report.lines.first().startsWith("Calendar: that isn't"), bad)
        }
        assertTrue(Endpoints.isCalendarUrl("  $ical  "))
    }

    @Test
    fun missingSettingsAreReportedPlainly() = runTest {
        val fake = Fake { ok(it) }
        val report = repo(fake, InMemoryCache(), { 0L }, url = null, loc = null).sync()
        assertEquals(listOf("Calendar: add your secret iCal address in Settings.", "Weather: set your location in Settings."), report.lines)
        assertTrue(fake.seen.isEmpty())
    }

    @Test
    fun twoSyncsAtOnceDownloadEachFileOnce() = runTest {
        val fake = Fake { delay(100); ok(it) }
        val r = repo(fake, InMemoryCache(), { 0L })
        listOf(async { r.sync() }, async { r.sync() }).awaitAll()
        assertEquals(3, fake.seen.size)
    }

    @Test
    fun forecastAddressesMatchTheWindowsUpdaterPlusTheWeatherView() {
        assertEquals(
            "https://api.open-meteo.com/v1/forecast?latitude=12.9716&longitude=77.5946" +
                "&current=temperature_2m,weather_code,is_day,apparent_temperature,relative_humidity_2m,wind_speed_10m,wind_direction_10m" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset,uv_index_max" +
                "&hourly=precipitation_probability,precipitation,temperature_2m,weather_code,is_day&timezone=auto&forecast_days=7",
            Endpoints.weatherUrl(bengaluru),
        )
        assertEquals(
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=-33.8688&longitude=151.2093" +
                "&hourly=pm2_5,pm10&past_days=1&forecast_days=1&timezone=auto",
            Endpoints.airUrl(Location(-33.8688, 151.2093, "Sydney")),
        )
        assertTrue(Endpoints.weatherUrl(Location(51.5, -0.12, "London")).contains("latitude=51.5&longitude=-0.12&"))
    }

    @Test
    fun downloadsEachPersonsCalendarIntoItsOwnFile() = runTest {
        val fake = Fake { ok(it) }
        val cache = InMemoryCache()
        val people = listOf(
            com.madroid.clockwall.repo.PersonCalendar("a1", "Alex", ical),
            com.madroid.clockwall.repo.PersonCalendar("s2", "Sam", null),
            com.madroid.clockwall.repo.PersonCalendar("j3", "Jamie", "https://example.com/not-a-calendar.ics"),
        )
        val r = WallRepository(WallRepository.httpClient(fake.engine), cache, { 1_000_000_000_000L }, { null }, { null }, { people })
        val report = r.sync()
        assertNotNull(cache.read(WallRepository.personFile("a1")))
        assertNull(cache.read(WallRepository.personFile("s2")))
        assertNull(cache.read(WallRepository.personFile("j3")))
        assertTrue(report.lines.any { it.startsWith("Alex's calendar: updated, 2 events") }, report.lines.toString())
        assertTrue(report.lines.any { it.startsWith("Sam's calendar: add their secret") }, report.lines.toString())
        assertTrue(report.lines.any { it.startsWith("Jamie's calendar: that isn't") }, report.lines.toString())
        assertFalse(report.lines.any { it.startsWith("Calendar:") }, "no family calendar is fine when there are people")
        assertFalse(report.lines.any { it.contains("private-") }, "the report never holds a link")
        assertEquals(1, fake.seen.count { it.contains("calendar.google.com") })
    }
}
