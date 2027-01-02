package com.madroid.clockwall

import com.madroid.clockwall.model.Location
import com.madroid.clockwall.setup.Cities
import com.madroid.clockwall.setup.SetupPayload
import com.madroid.clockwall.setup.SetupPayload.Result
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SetupTest {
    // Made up: never a real iCal link.
    private val fake = "https://calendar.google.com/calendar/ical/wall.test%40example.com/private-00000000000000000000000000000000/basic.ics"

    @Test fun readsTheSetupPagesCode() {
        val r = SetupPayload.parse("""{"v":1,"ical":"$fake","lat":12.9716,"lon":77.5946,"place":"Bengaluru"}""")
        val p = assertIs<Result.Ok>(r).payload
        assertEquals(fake, p.calendarUrl)
        assertEquals(Location(12.9716, 77.5946, "Bengaluru"), p.location)
        assertFalse(p.toString().contains("private-"), "toString must not print the link")
    }

    @Test fun eitherPartMayBeMissing() {
        assertEquals(null, assertIs<Result.Ok>(SetupPayload.parse("""{"v":1,"ical":"$fake"}""")).payload.location)
        val loc = assertIs<Result.Ok>(SetupPayload.parse("""{"v":1,"lat":-23.5505,"lon":-46.6333,"place":"São Paulo"}""")).payload
        assertEquals(null, loc.calendarUrl)
        assertEquals("São Paulo", loc.location!!.place)
        assertEquals("", assertIs<Result.Ok>(SetupPayload.parse("""{"v":1,"lat":1,"lon":2}""")).payload.location!!.place)
        // An unencoded @ in the path is still Google's host: the authority ends at the first slash.
        assertIs<Result.Ok>(SetupPayload.parse("""{"v":1,"ical":"${fake.replace("%40", "@")}"}"""))
    }

    @Test fun otherCodesAreNotClockWall() {
        for (t in listOf("hello", "{}", """{"v":1}""", """{"ical":"$fake"}""", """{"v":"1","ical":"$fake"}""", "[1,2]", "x".repeat(5000))) {
            assertEquals(Result.NotClockWall, SetupPayload.parse(t), t.take(40))
        }
        assertEquals(Result.NewerVersion, SetupPayload.parse("""{"v":2,"ical":"$fake"}"""))
    }

    @Test fun aCodeOfJustTheSecretAddressIsTheCalendar() {
        for (t in listOf(fake, "  $fake\n", fake.replace("basic.ics", "basic.ics?ctz=Asia%2FKolkata"))) {
            val p = assertIs<Result.Ok>(SetupPayload.parse(t), t.take(40)).payload
            assertEquals(t.trim(), p.calendarUrl)
            assertEquals(null, p.location)
        }
    }

    @Test fun otherLinksAreSaidToBeLinks() {
        for (t in listOf(
            "https://example.com",
            "http://calendar.google.com/calendar/ical/x/basic.ics",
            "https://calendar.google.com@evil.test/calendar/ical/x/basic.ics",
            "https://calendar.google.com/calendar/embed?src=x",
            "file:///Users/someone/ClockWall/setup-qr/index.html",
        )) {
            assertEquals(Result.OtherLink, SetupPayload.parse(t), t)
        }
    }

    @Test fun badPartsAreRejectedWithoutRepeatingTheLink() {
        val cases = listOf(
            """{"v":1,"ical":"http://calendar.google.com/calendar/ical/x/basic.ics"}""",
            """{"v":1,"ical":"https://evil.test/calendar/ical/x/basic.ics"}""",
            """{"v":1,"ical":"https://calendar.google.com@evil.test/calendar/ical/x/basic.ics"}""",
            """{"v":1,"ical":"https://calendar.google.com/calendar/embed?src=x"}""",
            """{"v":1,"lat":91,"lon":0}""",
            """{"v":1,"lat":10,"lon":"20"}""",
            """{"v":1,"lat":10}""",
            """{"v":1,"lat":true,"lon":1}""",
            """{"v":1,"ical":"","lat":null,"lon":null}""",
        )
        for (c in cases) {
            val r = SetupPayload.parse(c)
            assertIs<Result.Invalid>(r, c)
            assertFalse(r.reason.contains("evil") || r.reason.contains("private-"), r.reason)
        }
    }

    @Test fun encodeMatchesThePageAndReadsBack() {
        val p = SetupPayload(fake, Location(12.97164, 77.59461, "Bengaluru"))
        val text = SetupPayload.encode(p)
        assertEquals("""{"v":1,"ical":"$fake","lat":12.9716,"lon":77.5946,"place":"Bengaluru"}""", text)
        assertEquals(SetupPayload(fake, Location(12.9716, 77.5946, "Bengaluru")), assertIs<Result.Ok>(SetupPayload.parse(text)).payload)
    }

    @Test fun citySearchPutsNameMatchesFirstAndFoldsAccents() {
        assertEquals("Bengaluru", Cities.search("beng").first().name)
        assertEquals("São Paulo", Cities.search("sao").first().name)
        assertEquals("Bogotá", Cities.search("BOGOTA").first().name)
        assertTrue(Cities.search("york").any { it.name == "New York" })
        assertTrue(Cities.search("").isEmpty())
        assertEquals(8, Cities.search("india").size)
        assertEquals(Cities.ALL.size, Cities.ALL.map { it.label }.toSet().size, "no duplicate cities")
        for (c in Cities.ALL) assertTrue(c.latitude in -90.0..90.0 && c.longitude in -180.0..180.0, c.label)
    }

    // Made up too: a second fake address for a person.
    private val fake2 = "https://calendar.google.com/calendar/ical/alex.test%40example.com/private-11111111111111111111111111111111/basic.ics"

    @Test fun findsOnePersonsLinkInACode() {
        val sam = fake2.replace("alex.test", "sam.test")
        val both = SetupPayload(fake, null, listOf(SetupPayload.Person("Alex", fake2), SetupPayload.Person("Sam", sam)))
        assertEquals(sam, both.linkFor(" sam "))                  // their row, by name
        assertEquals(null, both.linkFor("Jamie"))                 // several others: can't tell
        assertEquals(fake2, SetupPayload(null, null, listOf(SetupPayload.Person("Alex", fake2))).linkFor("Alexander"))
        assertEquals(fake, SetupPayload(fake, null).linkFor("Jamie"))   // a code of just an address
        assertEquals(null, SetupPayload(null, Location(12.97, 77.59, "Bengaluru")).linkFor("Jamie"))
    }

    @Test fun readsPeople() {
        val p = assertIs<Result.Ok>(SetupPayload.parse("""{"v":1,"ical":"$fake","people":[{"name":" Alex ","ical":"$fake2"},{"name":"alex","ical":"$fake"},{"name":"Sam","ical":"$fake"}]}""")).payload
        assertEquals(listOf("Alex", "Sam"), p.people.map { it.name })     // trimmed; a repeated name counts once
        assertEquals(fake2, p.people[0].calendarUrl)
        assertFalse(p.toString().contains("private-"), "toString must not print the links")
        // People alone are enough, and the code round-trips
        val only = SetupPayload(null, null, listOf(SetupPayload.Person("Jamie", fake2)))
        assertEquals(only, assertIs<Result.Ok>(SetupPayload.parse(SetupPayload.encode(only))).payload)
    }

    @Test fun rejectsBadPeople() {
        assertIs<Result.Invalid>(SetupPayload.parse("""{"v":1,"people":[{"name":"","ical":"$fake"}]}"""))
        assertIs<Result.Invalid>(SetupPayload.parse("""{"v":1,"people":[{"name":"Alex","ical":"https://example.com/a.ics"}]}"""))
        assertIs<Result.Invalid>(SetupPayload.parse("""{"v":1,"people":"Alex"}"""))
        val seven = (1..7).joinToString(",") { """{"name":"P$it","ical":"$fake"}""" }
        assertIs<Result.Invalid>(SetupPayload.parse("""{"v":1,"people":[$seven]}"""))
    }
}
