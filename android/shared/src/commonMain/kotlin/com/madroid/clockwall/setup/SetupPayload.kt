package com.madroid.clockwall.setup

import com.madroid.clockwall.people.People
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import com.madroid.clockwall.model.Location
import com.madroid.clockwall.repo.Endpoints
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * What the setup QR code carries, made by android/setup-qr/index.html:
 * `{"v":1,"ical":"…","lat":12.97,"lon":77.59,"place":"Bengaluru","people":[{"name":"Alex","ical":"…"}]}`.
 * Any part may be missing, but not all. "people" (a colour per person) is optional; older versions of the app
 * ignore it, so it needed no new version number.
 *
 * A code that holds just the secret iCal address, made with any QR maker, is read as the calendar alone.
 */
data class SetupPayload(val calendarUrl: String?, val location: Location?, val people: List<Person> = emptyList()) {
    /** One person's name and secret calendar address. */
    /**
     * The calendar link this code gives for one person, scanned from their row in Settings: their entry by name,
     * else the only person in the code, else the code's calendar if it names no people (a code of just the
     * address). Null when it can't tell, such as a code for several other people.
     */
    fun linkFor(name: String): String? {
        people.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.let { return it.calendarUrl }
        if (people.size == 1) return people[0].calendarUrl
        return if (people.isEmpty()) calendarUrl else null
    }

    data class Person(val name: String, val calendarUrl: String) {
        override fun toString() = "Person($name, link set)"
    }

    /** Never prints the link. */
    override fun toString() = "SetupPayload(calendar=${if (calendarUrl != null) "set" else "none"}, location=$location, people=${people.map { it.name }})"

    sealed interface Result {
        data class Ok(val payload: SetupPayload) : Result
        /** A QR code, but not one from ClockWall's setup page. */
        data object NotClockWall : Result
        /** A web address, but not a Google Calendar secret address (an embed link, the setup page's own address, …). */
        data object OtherLink : Result
        /** From a newer setup page than this app understands. */
        data object NewerVersion : Result
        /** A ClockWall code with something wrong in it; [reason] is safe to show (it never repeats the link). */
        data class Invalid(val reason: String) : Result
    }

    companion object {
        const val VERSION = 1
        private const val MAX_TEXT = 4096
        private const val MAX_PLACE = 80
        const val MAX_NAME = 30
        private val json = Json { ignoreUnknownKeys = true }
        private val LINK = Regex("""[a-z][a-z0-9+.-]*://\S*""", RegexOption.IGNORE_CASE)

        fun parse(text: String): Result {
            if (text.length > MAX_TEXT) return Result.NotClockWall
            val t = text.trim()
            // Just the secret address: checked exactly as if it had been typed in.
            if (Endpoints.isCalendarUrl(t)) return Result.Ok(SetupPayload(t, null))
            if (LINK.matches(t)) return Result.OtherLink
            val obj = runCatching { json.parseToJsonElement(t).jsonObject }.getOrNull() ?: return Result.NotClockWall
            val v = (obj["v"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return Result.NotClockWall
            if (!obj.containsKey("ical") && !obj.containsKey("lat") && !obj.containsKey("people")) return Result.NotClockWall
            if (v > VERSION) return Result.NewerVersion
            if (v < 1) return Result.NotClockWall

            val ical = obj.string("ical")?.trim()?.takeIf { it.isNotEmpty() }
            if (ical != null && !Endpoints.isCalendarUrl(ical)) {
                return Result.Invalid("The calendar link in this code isn't a Google Calendar secret address.")
            }
            val location = when {
                obj["lat"] == null && obj["lon"] == null -> null
                else -> {
                    val lat = obj.number("lat")
                    val lon = obj.number("lon")
                    if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                        return Result.Invalid("The location in this code isn't a valid latitude and longitude.")
                    }
                    val place = obj.string("place")?.trim().orEmpty().take(MAX_PLACE)
                    Location(lat, lon, place)
                }
            }
            val people = mutableListOf<Person>()
            when (val arr = obj["people"]) {
                null, is JsonNull -> {}
                is JsonArray -> for (item in arr) {
                    val o = item as? JsonObject ?: return Result.Invalid("A person in this code isn't written the right way.")
                    val name = o.string("name")?.trim().orEmpty().take(MAX_NAME)
                    val link = o.string("ical")?.trim().orEmpty()
                    if (name.isEmpty()) return Result.Invalid("A person in this code has no name.")
                    if (!Endpoints.isCalendarUrl(link)) return Result.Invalid("$name's calendar link in this code isn't a Google Calendar secret address.")
                    if (people.none { it.name.equals(name, ignoreCase = true) }) people += Person(name, link)
                }
                else -> return Result.Invalid("The people in this code aren't written the right way.")
            }
            if (people.size > People.MAX) return Result.Invalid("This code has more than ${People.MAX} people; ClockWall shows up to ${People.MAX}.")
            if (ical == null && location == null && people.isEmpty()) return Result.Invalid("This code has neither a calendar nor a location in it.")
            return Result.Ok(SetupPayload(ical, location, people))
        }

        /** The payload as the setup page writes it. Used by tests and to show a code on screen in the future. */
        fun encode(p: SetupPayload): String {
            val parts = mutableListOf("\"v\":$VERSION")
            p.calendarUrl?.let { parts += "\"ical\":" + JsonPrimitive(it) }
            p.location?.let {
                parts += "\"lat\":${Endpoints.coord(it.latitude)}"
                parts += "\"lon\":${Endpoints.coord(it.longitude)}"
                if (it.place.isNotEmpty()) parts += "\"place\":" + JsonPrimitive(it.place)
            }
            if (p.people.isNotEmpty()) {
                parts += "\"people\":" + p.people.joinToString(",", "[", "]") { "{\"name\":" + JsonPrimitive(it.name) + ",\"ical\":" + JsonPrimitive(it.calendarUrl) + "}" }
            }
            return parts.joinToString(",", "{", "}")
        }

        private fun JsonObject.string(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
        private fun JsonObject.number(k: String): Double? =
            (this[k] as? JsonPrimitive)?.takeIf { !it.isString && it.booleanOrNull == null }?.doubleOrNull?.takeIf { it.isFinite() }
    }
}
