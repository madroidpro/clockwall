package com.madroid.clockwall.people

import com.madroid.clockwall.model.Event
import com.madroid.clockwall.model.JS_WS

/**
 * Colour per person: each person has their own calendar, a colour and an initial. The same rules as
 * peopleColors(), initialOf(), namePrefix() and mergePeople() in clock-wall.html; the parity test checks them.
 */
object People {
    /** Eight colours that read on the dark panels and on the day scenes. Mint stays the family calendar's. */
    val COLORS: List<Pair<String, String>> = listOf(
        "coral" to "#ff8a7a", "amber" to "#f4c15d", "lime" to "#a6d86a", "teal" to "#4fd1c5",
        "sky" to "#6cb8ff", "violet" to "#b39dff", "pink" to "#f48fc7", "sand" to "#d9b68c",
    )
    const val MAX = 6
    /** The family calendar's colour: the app's mint. */
    const val FAMILY_COLOR = "#a8d8cc"

    private val TRIM = Regex("^$JS_WS+|$JS_WS+$")
    private val COLON = Regex("^[ \t]*:[ \t]*")

    /**
     * Which colour each person gets, by place in [COLORS]. A colour asked for by name is kept unless an
     * earlier person already has it; everyone else gets the next unused colour, in order.
     */
    fun colors(asked: List<String?>): List<Int> {
        val used = HashSet<Int>()
        val out = asked.map { a ->
            val name = (a ?: "").replace(TRIM, "").lowercase()
            val j = COLORS.indexOfFirst { it.first == name }
            if (j >= 0 && j !in used) { used += j; j } else -1
        }.toMutableList()
        for (i in out.indices) {
            if (out[i] >= 0) continue
            var k = COLORS.indices.firstOrNull { it !in used } ?: -1
            if (k < 0) k = i % COLORS.size
            used += k
            out[i] = k
        }
        return out
    }

    fun initial(name: String?): String {
        val n = (name ?: "").replace(TRIM, "")
        return if (n.isEmpty()) "?" else n.substring(0, 1).uppercase()
    }

    /** "Alex: haircut" in the family calendar belongs to Alex. Returns the rest of the title, or null. */
    fun namePrefix(title: String, name: String): String? {
        val n = name.replace(TRIM, "")
        if (n.isEmpty() || title.length <= n.length || title.substring(0, n.length).lowercase() != n.lowercase()) return null
        val m = COLON.find(title.substring(n.length)) ?: return null
        return title.substring(n.length + m.value.length).ifEmpty { null }
    }

    /** One calendar's events; [who] is -1 for the family calendar, or the person's place. */
    class Group(val who: Int, val events: List<Event>)

    /**
     * Gives each event its people and shows an event that's in more than one calendar once, with everyone's
     * initials. With only the family calendar and no names, the events are as they were.
     */
    fun merge(groups: List<Group>, names: List<String>, match: Boolean): List<Event> {
        class Seen(val at: Int, val group: Int)
        val out = mutableListOf<Event>()
        val seen = HashMap<String, Seen>()
        groups.forEachIndexed { g, group ->
            for (e in group.events) {
                var title = e.title
                var who = if (group.who >= 0) listOf(group.who) else emptyList()
                if (group.who < 0 && match) {
                    for (j in names.indices) {
                        val rest = namePrefix(title, names[j]) ?: continue
                        who = listOf(j); title = rest; break
                    }
                }
                val key = title + "\n" + e.start + "\n" + e.end + "\n" + (if (e.allDay) 1 else 0)
                val r = seen[key]
                if (r != null && r.group != g) {
                    val old = out[r.at]
                    out[r.at] = old.copy(who = (old.who + who.filter { it !in old.who }).sorted(), marked = old.marked || e.marked)
                    continue
                }
                out += e.copy(title = title, who = who)
                if (r == null) seen[key] = Seen(out.size - 1, g)
            }
        }
        if (groups.size > 1) out.sortWith(compareBy<Event> { it.start }.thenBy { if (it.allDay) 0 else 1 })
        return out
    }
}
