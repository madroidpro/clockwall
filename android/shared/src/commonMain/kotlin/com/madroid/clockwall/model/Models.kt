package com.madroid.clockwall.model

/**
 * One calendar event, or one occurrence of a repeating event. Times are epoch ms.
 * [marked] is set when the title started or ended with a * or star (a countdown event);
 * the marks are already removed from [title] by then. [who] lists the people it belongs to, by their
 * place in the people list; empty means the shared family calendar.
 */
data class Event(
    val title: String,
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val desc: String = "",
    val marked: Boolean = false,
    val who: List<Int> = emptyList(),
)

/** Which events get a countdown chip: titles marked with a * or star, every all-day event, or none. */
enum class CountdownMode(val key: String) {
    MARK("mark"), ALL_DAY("allday"), OFF("off");

    companion object {
        fun fromKey(k: String?): CountdownMode = entries.firstOrNull { it.key == k } ?: MARK
    }
}

/** The eight layouts of the web version, a to h. E to H are the big-text layouts. */
enum class Layout(val letter: Char) {
    A('a'), B('b'), C('c'), D('d'), E('e'), F('f'), G('g'), H('h');

    val isBig: Boolean get() = letter in "efgh"

    companion object {
        fun fromLetter(c: Char?): Layout = entries.firstOrNull { it.letter == c } ?: A
    }
}

/** A place for the forecast and air quality, as in weather-location.txt. */
data class Location(val latitude: Double, val longitude: Double, val place: String)
