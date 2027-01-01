package io.github.madroidpro.clockwall.repo

import io.github.madroidpro.clockwall.model.Location
import io.github.madroidpro.clockwall.model.MINUTE_MS
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A downloaded file kept in the app's private storage, exactly as received. */
data class CachedFile(val text: String, val savedAt: Long)

/**
 * Where downloads are kept. A failed download never overwrites the last good copy.
 * The Android app stores these as files in its private storage.
 */
interface DataCache {
    suspend fun read(name: String): CachedFile?
    suspend fun write(name: String, text: String, savedAt: Long)
}

class InMemoryCache : DataCache {
    private val files = HashMap<String, CachedFile>()
    override suspend fun read(name: String) = files[name]
    override suspend fun write(name: String, text: String, savedAt: Long) { files[name] = CachedFile(text, savedAt) }
}

/** How often each source is downloaded, matching update-calendar.ps1. */
object Staleness {
    const val CALENDAR_MIN = 14
    const val WEATHER_MIN = 14
    const val AIR_MIN = 55

    fun isDue(saved: CachedFile?, now: Long, minutes: Int, force: Boolean): Boolean =
        force || saved == null || now - saved.savedAt >= minutes * MINUTE_MS
}

/** What a sync did, one line per source, in the same words as update-log.txt. Never holds the iCal address. */
data class SyncReport(val lines: List<String>, val changed: Set<String>)

/**
 * Downloads the calendar, forecast and air quality when they are due, and keeps them in [cache].
 * Only one sync runs at a time: the background worker and the screen's own refresh share this lock,
 * so the same file is never downloaded twice at once.
 */
class WallRepository(
    private val client: HttpClient,
    private val cache: DataCache,
    private val now: () -> Long,
    private val calendarUrl: suspend () -> String?,
    private val location: suspend () -> Location?,
) {
    private val lock = Mutex()

    suspend fun sync(force: Boolean = false): SyncReport = lock.withLock {
        val lines = mutableListOf<String>()
        val changed = mutableSetOf<String>()
        val t = now()

        // ---------- Calendar ----------
        if (Staleness.isDue(cache.read(CALENDAR), t, Staleness.CALENDAR_MIN, force)) {
            val url = calendarUrl()?.trim().orEmpty()
            if (url.isEmpty()) {
                lines += "Calendar: add your secret iCal address in Settings."
            } else if (!Endpoints.isCalendarUrl(url)) {
                lines += "Calendar: that isn't a Google Calendar secret iCal address."
            } else {
                when (val r = getText(url)) {
                    is Fetch.Ok -> if (r.text.trimStart().startsWith("BEGIN:VCALENDAR")) {
                        cache.write(CALENDAR, r.text, now())
                        changed += CALENDAR
                        lines += "Calendar: updated, ${r.text.split("BEGIN:VEVENT").size - 1} events in the file."
                    } else {
                        lines += "Calendar: download failed, kept the previous one. The address didn't return a calendar."
                    }
                    // The reason never includes the address, which is a secret
                    is Fetch.Failed -> lines += "Calendar: download failed, kept the previous one. ${r.reason}"
                }
            }
        }

        // ---------- Weather and air quality, for the same location ----------
        val weatherDue = Staleness.isDue(cache.read(WEATHER), t, Staleness.WEATHER_MIN, force)
        val airDue = Staleness.isDue(cache.read(AIR), t, Staleness.AIR_MIN, force)
        val loc = if (weatherDue || airDue) location() else null
        if ((weatherDue || airDue) && loc == null) lines += "Weather: set your location in Settings."
        if (loc != null && weatherDue) {
            when (val r = getText(Endpoints.weatherUrl(loc))) {
                is Fetch.Ok -> if (r.text.trimStart().startsWith("{") && r.text.contains("\"daily\"")) {
                    cache.write(WEATHER, r.text, now())
                    changed += WEATHER
                    lines += "Weather: updated for ${loc.place}."
                } else {
                    lines += "Weather: download failed, kept the previous one."
                }
                is Fetch.Failed -> lines += "Weather: download failed, kept the previous one. ${r.reason}"
            }
        }
        if (loc != null && airDue) {
            when (val r = getText(Endpoints.airUrl(loc))) {
                is Fetch.Ok -> if (r.text.trimStart().startsWith("{") && r.text.contains("\"hourly\"")) {
                    cache.write(AIR, r.text, now())
                    changed += AIR
                    lines += "Air quality: updated."
                } else {
                    lines += "Air quality: download failed, kept the previous one."
                }
                is Fetch.Failed -> lines += "Air quality: download failed, kept the previous one. ${r.reason}"
            }
        }
        SyncReport(lines, changed)
    }

    private sealed interface Fetch {
        class Ok(val text: String) : Fetch
        class Failed(val reason: String) : Fetch
    }

    /**
     * GET with redirects followed by hand, so every hop is checked against [Endpoints.isAllowed].
     * Reasons are short and generic: exception messages can contain the address, so they're never used.
     */
    private suspend fun getText(start: String): Fetch {
        var url = start
        repeat(MAX_REDIRECTS + 1) {
            if (!Endpoints.isAllowed(url)) return Fetch.Failed("Blocked a request to a site ClockWall doesn't use.")
            val resp = try {
                client.get(url) { header(HttpHeaders.Accept, "*/*") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return Fetch.Failed("No connection, or the server didn't answer.")
            }
            val code = resp.status.value
            if (code in 300..399) {
                val next = resp.headers[HttpHeaders.Location] ?: return Fetch.Failed("The server sent a redirect with no address.")
                url = URLBuilder(url).takeFrom(next).buildString()
                return@repeat
            }
            if (!resp.status.isSuccess()) return Fetch.Failed("The server answered $code.")
            // UTF-8 always, as the updater reads it
            val text = try { resp.bodyAsBytes().decodeToString() } catch (e: CancellationException) { throw e } catch (e: Exception) {
                return Fetch.Failed("The download was cut off.")
            }
            return Fetch.Ok(text)
        }
        return Fetch.Failed("Too many redirects.")
    }

    companion object {
        const val CALENDAR = "calendar.ics"
        const val WEATHER = "weather.json"
        const val AIR = "air.json"
        private const val MAX_REDIRECTS = 5

        /** HTTP client settings for the app: redirects are followed by hand, with a 60 second limit like the updater. */
        fun clientConfig(): HttpClientConfig<*>.() -> Unit = {
            followRedirects = false
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 60_000
                connectTimeoutMillis = 20_000
            }
        }

        fun httpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine, clientConfig())
    }
}
