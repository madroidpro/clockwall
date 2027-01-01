package io.github.madroidpro.clockwall.todo

import io.github.madroidpro.clockwall.model.Event
import io.github.madroidpro.clockwall.model.JS_WS
import io.github.madroidpro.clockwall.model.JS_WS_CHARS

/** One to-do item. [key] is the lower-cased text, used to remember ticks. [tickedAt] is set for done items. */
data class TodoItem(val text: String, val key: String, val tickedAt: Long? = null)

/**
 * Today's to-do items, split into open and recently ticked.
 * [ticks] is the tick map with ticks for removed items forgotten; save it when [ticksChanged].
 */
data class TodoState(
    val open: List<TodoItem>,
    val done: List<TodoItem>,
    val show: Boolean,
    val ticks: Map<String, Long>,
    val ticksChanged: Boolean,
) {
    val label: String get() = "To-do · ${open.size} left"
}

/**
 * The to-do list comes from an event called To-do: its description holds one item per line
 * (* Bring milk). Ticks are kept on the tablet only, since the wall can read the calendar but
 * not change it. Ported from the To-do section of ClockWall/clock-wall.html.
 */
object Todo {
    /** Ticked items hide 24 hours after the tick. */
    const val KEEP_MS = 86_400_000L

    private val TITLE = Regex("^$JS_WS*to[$JS_WS_CHARS-]?dos?($JS_WS+list)?$JS_WS*:?$JS_WS*$", RegexOption.IGNORE_CASE)
    private val HTML_TAG = Regex("<[a-z/][^>]*>", RegexOption.IGNORE_CASE)
    private val BR = Regex("<$JS_WS*br$JS_WS*/?>", RegexOption.IGNORE_CASE)
    private val BLOCK = Regex("<$JS_WS*/?$JS_WS*(p|div|li|ul|ol)\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val ANY_TAG = Regex("<[^>]*>")
    private val INLINE_SPLIT = Regex("$JS_WS+[*\u2022]$JS_WS+")
    private val BULLET = Regex("^$JS_WS*(?:[*\\-+\u2022\u00b7\u25e6\u25aa\u2023\u2013]+|\\[[ xX]?\\]|\\d+[.)])$JS_WS*")
    private val SPACES = Regex("$JS_WS+")
    private val TRIM = Regex("^$JS_WS+|$JS_WS+$")

    fun isTodoTitle(t: String?): Boolean = TITLE.matches(t ?: "")

    /** The items in a To-do event's description: plain text, Google's HTML, or "* a * b" on one line. */
    fun items(text: String?): List<String> {
        var s = (text ?: "").replace(Regex("\\\\[nN]"), "\n").replace(Regex("\\\\([,;\\\\])"), "$1")
        if (HTML_TAG.containsMatchIn(s)) {   // Google Calendar on the web can save formatted text
            s = s.replace(BR, "\n").replace(BLOCK, "\n").replace(ANY_TAG, "")
        }
        s = s.replace(Regex("&nbsp;", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("&lt;", RegexOption.IGNORE_CASE), "<")
            .replace(Regex("&gt;", RegexOption.IGNORE_CASE), ">")
            .replace(Regex("&quot;", RegexOption.IGNORE_CASE), "\"")
            .replace(Regex("&#39;|&#x27;", RegexOption.IGNORE_CASE), "'")
            .replace(Regex("&amp;", RegexOption.IGNORE_CASE), "&")
        val out = mutableListOf<String>()
        for (line in s.split(Regex("\r?\n"))) {
            for (part in line.split(INLINE_SPLIT)) {
                val t = BULLET.replaceFirst(part, "").replace(SPACES, " ").replace(TRIM, "")
                if (t.isNotEmpty()) out.add(t)
            }
        }
        return out
    }

    /** Items from the To-do event(s) running at [now], with ticks applied. */
    fun state(todoEvents: List<Event>, ticks: Map<String, Long>, now: Long, showTodos: Boolean, ready: Boolean = true): TodoState {
        val seen = HashSet<String>()
        val open = mutableListOf<TodoItem>()
        val done = mutableListOf<TodoItem>()
        for (e in todoEvents) {
            if (!(e.start <= now && e.end > now)) continue
            for (text in items(e.desc)) {
                val key = text.lowercase()
                if (!seen.add(key)) continue
                val t = ticks[key]
                if (t == null || t == 0L) open.add(TodoItem(text, key))
                else if (now - t < KEEP_MS) done.add(TodoItem(text, key, t))
            }
        }
        done.sortBy { it.tickedAt }
        var kept = ticks
        var changed = false
        if (ready) {   // forget ticks for items that were removed, so a re-added item starts unticked
            kept = ticks.filterKeys { it in seen }
            changed = kept.size != ticks.size
        }
        return TodoState(open, done, showTodos && open.isNotEmpty(), kept, changed)
    }

    /** Ticks or unticks [key]. */
    fun toggle(ticks: Map<String, Long>, key: String, now: Long): Map<String, Long> =
        if (ticks[key].let { it != null && it != 0L }) ticks - key else ticks + (key to now)
}
