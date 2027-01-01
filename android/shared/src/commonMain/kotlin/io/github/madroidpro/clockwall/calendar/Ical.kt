package io.github.madroidpro.clockwall.calendar

import io.github.madroidpro.clockwall.model.Event
import io.github.madroidpro.clockwall.model.WallClock
import io.github.madroidpro.clockwall.model.jsParseInt

/**
 * A small iCalendar reader that expands repeating events into a time window.
 * Ported from `ICAL` in ClockWall/clock-wall.html and kept line-for-line equivalent,
 * so both versions show the same events; the parity tests check this.
 *
 * Times with a TZID use that zone's fixed offset when the file's VTIMEZONE has no
 * daylight saving (e.g. Asia/Kolkata); otherwise they are read as the tablet's local time.
 */
class Ical(private val clock: WallClock) {

    private class Line(val name: String, val params: Map<String, String>, val value: String)
    private class Parsed(val ms: Long, val allDay: Boolean)
    private class Rule(
        val freq: String?,
        val interval: Int,
        val count: Int?,
        val until: Long?,
        val byDay: List<String>?,
        val byMonthDay: List<String>?,
        val byMonth: List<String>?,
    )
    private class Vevent {
        val exdates = mutableListOf<Long>()
        var lines: MutableList<Line>? = mutableListOf()
        var title: String? = null
        var uid: String? = null
        var desc: String? = null
        var status: String? = null
        var start: Long? = null
        var allDay = false
        var end: Long? = null
        var duration: Long? = null
        var rule: Rule? = null
        var recurId: Long? = null
    }
    private class Zone(var id: String? = null, var offset: Int? = null, var dst: Boolean = false)

    private fun unfold(text: String): List<String> =
        text.replace(Regex("\r\n[ \t]"), "").replace(Regex("\n[ \t]"), "").split(Regex("\r?\n"))

    private fun parseLine(line: String): Line {
        var inQ = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') inQ = !inQ else if (c == ':' && !inQ) break
            i++
        }
        val parts = line.substring(0, i).split(";")
        val params = HashMap<String, String>()
        for (j in 1 until parts.size) {
            val eq = parts[j].indexOf("=")
            if (eq > 0) params[parts[j].substring(0, eq).uppercase()] = parts[j].substring(eq + 1).replace(QUOTES, "")
        }
        return Line(parts[0].uppercase(), params, if (i + 1 <= line.length) line.substring(minOf(i + 1, line.length)) else "")
    }

    private fun unescapeText(s: String): String =
        s.replace(Regex("\\\\[nN]"), " ").replace(Regex("\\\\([,;\\\\])"), "$1")

    private fun parseOffset(v: String): Int? {
        val m = Regex("^([+-])(\\d\\d)(\\d\\d)").find(v) ?: return null
        val mins = m.groupValues[2].toInt() * 60 + m.groupValues[3].toInt()
        return if (m.groupValues[1] == "-") -mins else mins
    }

    /** Digits at [from] for [len] characters, like `+v.substr(from, len)`; an empty piece reads as 0. */
    private fun num(v: String, from: Int, len: Int): Int? {
        if (from >= v.length) return 0
        val piece = v.substring(from, minOf(v.length, from + len))
        return if (piece.isEmpty()) 0 else piece.toIntOrNull()
    }

    private fun parseDate(v: String, params: Map<String, String>, zones: Map<String, Int?>): Parsed? {
        val y = num(v, 0, 4) ?: return null
        val mo = (num(v, 4, 2) ?: return null) - 1
        val d = num(v, 6, 2) ?: return null
        if (params["VALUE"] == "DATE" || EIGHT_DIGITS.matches(v)) return Parsed(clock.ms(y, mo, d), true)
        val h = num(v, 9, 2) ?: return null
        val mi = num(v, 11, 2) ?: return null
        val s = num(v, 13, 2) ?: return null
        if (v.length > 15 && v[15] == 'Z') return Parsed(WallClock.utcMs(y, mo, d, h, mi, s), false)
        val tzid = params["TZID"]
        val offset = if (tzid != null) zones[tzid] else null
        if (offset != null) return Parsed(WallClock.utcMs(y, mo, d, h, mi, s) - offset * 60_000L, false)
        return Parsed(clock.ms(y, mo, d, h, mi, s), false)
    }

    private fun parseDuration(v: String): Long {
        val m = DURATION.find(v) ?: return 0
        val g = m.groupValues
        fun n(i: Int) = if (g[i].isEmpty()) 0L else g[i].toLong()
        val ms = ((n(2) * 7 + n(3)) * 86_400 + n(4) * 3600 + n(5) * 60 + n(6)) * 1000
        return if (g[1] == "-") -ms else ms
    }

    private fun parseRule(v: String, zones: Map<String, Int?>): Rule {
        var freq: String? = null
        var interval = 1
        var count: Int? = null
        var until: Long? = null
        var byDay: List<String>? = null
        var byMonthDay: List<String>? = null
        var byMonth: List<String>? = null
        for (part in v.split(";")) {
            val kv = part.split("=")
            val k = kv[0].uppercase()
            val value = kv.getOrElse(1) { "" }
            when (k) {
                "FREQ" -> freq = value.uppercase()
                "INTERVAL" -> interval = jsParseInt(value).let { if (it == null || it == 0) 1 else it }
                "COUNT" -> count = jsParseInt(value)
                "UNTIL" -> until = parseDate(value, emptyMap(), zones)?.ms
                "BYDAY" -> byDay = value.uppercase().split(",")
                "BYMONTHDAY" -> byMonthDay = value.split(",")
                "BYMONTH" -> byMonth = value.split(",")
            }
        }
        return Rule(freq, interval, count, until, byDay, byMonthDay, byMonth)
    }

    /** Day numbers in month m0 of year y that the rule picks, sorted. */
    private fun monthDays(y: Int, m0: Int, rule: Rule, defDay: Int): List<Int> {
        val dim = WallClock.daysInMonth(y, m0)
        val out = mutableListOf<Int>()
        if (rule.byDay != null) {
            for (code in rule.byDay) {
                val mt = BYDAY.matchEntire(code) ?: continue
                val wd = DAYMAP[mt.groupValues[2]] ?: continue
                val all = (1..dim).filter { WallClock.weekdayOf(y, m0, it) == wd }
                if (mt.groupValues[1].isNotEmpty()) {
                    val ord = jsParseInt(mt.groupValues[1]) ?: continue
                    val pick = if (ord > 0) all.getOrNull(ord - 1) else all.getOrNull(all.size + ord)
                    if (pick != null) out.add(pick)
                } else {
                    out.addAll(all)
                }
            }
        } else if (rule.byMonthDay != null) {
            for (s in rule.byMonthDay) {
                var n = jsParseInt(s) ?: continue
                if (n < 0) n = dim + 1 + n
                if (n in 1..dim) out.add(n)
            }
        } else if (defDay <= dim) {
            out.add(defDay)
        }
        out.sort()
        return out
    }

    /** All start times of a repeating event, up to [limit]. */
    private fun occurrences(start: Long, rule: Rule, limit: Long): List<Long> {
        val res = mutableListOf<Long>()
        var count = 0
        var stop = false
        val p = clock.parts(start)
        val sy = p.year
        val sm = p.month.ordinal
        val sd = p.day
        val sh = p.hour
        val smi = p.minute
        val ss = p.second
        val iv = rule.interval
        var guard = 0

        fun emit(dt: Long) {
            if (dt < start) return
            if ((rule.until != null && dt > rule.until) || dt > limit) { stop = true; return }
            count++
            if (rule.count != null && rule.count != 0 && count > rule.count) { stop = true; return }
            res.add(dt)
        }

        when (rule.freq) {
            "DAILY" -> {
                var k = 0
                while (!stop && guard < 20000) {
                    val dd = clock.ms(sy, sm, sd + k, sh, smi, ss)
                    var skip = false
                    if (rule.byDay != null) {
                        val wd = clock.weekday(dd)
                        val ok = rule.byDay.any { DAYMAP[it.takeLast(2)] == wd }
                        if (!ok) { if (dd > limit) break; skip = true }
                    }
                    if (!skip) emit(dd)
                    k += iv; guard++
                }
            }
            "WEEKLY" -> {
                val off = (clock.weekday(start) + 6) % 7
                val wdays = mutableListOf<Int>()
                rule.byDay?.forEach { code -> DAYMAP[code.takeLast(2)]?.let { wdays.add((it + 6) % 7) } }
                if (wdays.isEmpty()) wdays.add(off)
                wdays.sort()
                var k = 0
                while (!stop && guard < 5000) {
                    var i = 0
                    while (i < wdays.size && !stop) {
                        emit(clock.ms(sy, sm, sd - off + k * 7 + wdays[i], sh, smi, ss))
                        i++
                    }
                    k += iv; guard++
                }
            }
            "MONTHLY" -> {
                var k = 0
                while (!stop && guard < 3000) {
                    val first = clock.ms(sy, sm + k, 1)
                    if (first > limit) break
                    val fd = WallClock.normalDate(sy, sm + k, 1)
                    val days = monthDays(fd.year, fd.month.ordinal, rule, sd)
                    var i = 0
                    while (i < days.size && !stop) {
                        emit(clock.ms(fd.year, fd.month.ordinal, days[i], sh, smi, ss))
                        i++
                    }
                    k += iv; guard++
                }
            }
            "YEARLY" -> {
                val months = if (rule.byMonth != null) rule.byMonth.mapNotNull { s -> jsParseInt(s)?.let { it - 1 } } else listOf(sm)
                val sorted = months.sorted()
                var k = 0
                while (!stop && guard < 500) {
                    val yr = sy + k
                    if (clock.ms(yr, 0, 1) > limit) break
                    var mi = 0
                    while (mi < sorted.size && !stop) {
                        val md = monthDays(yr, sorted[mi], rule, sd)
                        var i = 0
                        while (i < md.size && !stop) {
                            emit(clock.ms(yr, sorted[mi], md[i], sh, smi, ss))
                            i++
                        }
                        mi++
                    }
                    k += iv; guard++
                }
            }
            else -> emit(start)
        }
        return res
    }

    private fun parse(text: String): List<Vevent> {
        val zones = HashMap<String, Int?>()
        val events = mutableListOf<Vevent>()
        var ev: Vevent? = null
        var tz: Zone? = null
        var depth = 0
        for (raw in unfold(text)) {
            if (raw.isEmpty()) continue
            val p = parseLine(raw)
            if (p.name == "BEGIN") {
                if (p.value == "VEVENT") { ev = Vevent(); depth = 0 }
                else if (p.value == "VTIMEZONE") tz = Zone()
                else if (ev != null) depth++
                else if (tz != null && p.value == "DAYLIGHT") tz.dst = true
                continue
            }
            if (p.name == "END") {
                if (p.value == "VEVENT" && ev != null) { events.add(ev); ev = null }
                else if (p.value == "VTIMEZONE" && tz != null) {
                    tz.id?.let { zones[it] = if (tz.dst) null else tz.offset }
                    tz = null
                } else if (ev != null && depth > 0) depth--
                continue
            }
            if (ev != null && depth == 0) ev.lines!!.add(p)
            else if (tz != null) {
                if (p.name == "TZID") tz.id = p.value
                else if (p.name == "TZOFFSETTO" && !tz.dst) tz.offset = parseOffset(p.value)
            }
        }
        // Read event properties once all time zones are known
        for (e in events) {
            for (p in e.lines!!) {
                when (p.name) {
                    "SUMMARY" -> e.title = unescapeText(p.value)
                    "UID" -> e.uid = p.value
                    "DESCRIPTION" -> e.desc = p.value
                    "STATUS" -> e.status = p.value.uppercase()
                    "DTSTART" -> parseDate(p.value, p.params, zones)?.let { e.start = it.ms; e.allDay = it.allDay }
                    "DTEND" -> e.end = parseDate(p.value, p.params, zones)?.ms
                    "DURATION" -> e.duration = parseDuration(p.value)
                    "RRULE" -> e.rule = parseRule(p.value, zones)
                    "RECURRENCE-ID" -> e.recurId = parseDate(p.value, p.params, zones)?.ms
                    "EXDATE" -> for (v in p.value.split(",")) parseDate(v, p.params, zones)?.let { e.exdates.add(it.ms) }
                }
            }
            e.lines = null
        }
        return events
    }

    /** Events that overlap [from, to), sorted by start time with all-day events first. */
    fun expand(text: String, from: Long, to: Long): List<Event> {
        val events = parse(text)
        val moved = HashSet<String>()
        val out = mutableListOf<Event>()
        for (e in events) {
            if (e.recurId != null && !e.uid.isNullOrEmpty()) moved.add(e.uid + "|" + e.recurId)
        }
        fun add(e: Vevent, s: Long) {
            val start = e.start!!
            val dur = e.end?.let { it - start } ?: e.duration ?: (if (e.allDay) 86_400_000L else 0L)
            val en = s + dur
            if ((en > from || s >= from) && s < to) {
                out.add(Event(e.title.takeUnless { it.isNullOrEmpty() } ?: "(No title)", s, en, e.allDay, e.desc ?: ""))
            }
        }
        for (e in events) {
            val start = e.start ?: continue
            if (e.status == "CANCELLED") continue
            val rule = e.rule
            if (e.recurId != null || rule == null) { add(e, start); continue }
            for (ms in occurrences(start, rule, to)) {
                if (ms in e.exdates) continue
                if ((e.uid ?: "") + "|" + ms in moved) continue
                add(e, ms)
            }
        }
        return out.sortedWith(compareBy<Event> { it.start }.thenBy { if (it.allDay) 0 else 1 })
    }

    companion object {
        private val DAYMAP = mapOf("SU" to 0, "MO" to 1, "TU" to 2, "WE" to 3, "TH" to 4, "FR" to 5, "SA" to 6)
        private val QUOTES = Regex("^\"|\"$")
        private val EIGHT_DIGITS = Regex("^\\d{8}$")
        private val BYDAY = Regex("^([+-]?\\d+)?([A-Z]{2})$")
        private val DURATION = Regex("^([+-])?P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$")
    }
}
