package com.madroid.clockwall.ui.wall

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import com.madroid.clockwall.model.Event
import com.madroid.clockwall.ui.PersonUi
import com.madroid.clockwall.ui.theme.Inter
import com.madroid.clockwall.ui.theme.LocalWall

/*
 * Colour per person, as whoMark(), withWho() and whoBar() in the web version: an event's people show as
 * overlapping initials in their colours in front of its title, and cards get a colour bar down the left.
 * Family-calendar events (no one in Event.who) look as they always have.
 */

private val INITIAL_TEXT = Color(0xFF10201C)
private val RING = Color(0xD90A1218)

fun whoOf(ev: Event, people: List<PersonUi>): List<PersonUi> = ev.who.mapNotNull { people.getOrNull(it) }

/** "Alex", "Alex and Sam", "Alex, Sam and Jamie". */
fun whoNames(ev: Event, people: List<PersonUi>): String {
    val n = whoOf(ev, people).map { it.name }
    return if (n.size > 1) n.dropLast(1).joinToString(", ") + " and " + n.last() else n.firstOrNull().orEmpty()
}

/** Overlapping circles, [size] across, each with the person's initial. */
@Composable
fun Initials(who: List<PersonUi>, size: Dp, modifier: Modifier = Modifier) {
    val step = size * 0.72f
    Box(modifier.width(size + step * (who.size - 1)).size(width = size + step * (who.size - 1), height = size)) {
        val fs = with(LocalDensity.current) { (size * 0.6f).toSp() }
        who.forEachIndexed { i, p ->
            Box(
                Modifier.offset(x = step * i).size(size).clip(CircleShape).background(p.color).border(size * 0.08f, RING, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(p.initial, style = TextStyle(color = INITIAL_TEXT, fontSize = fs, fontWeight = FontWeight.SemiBold, fontFamily = Inter, lineHeight = fs))
            }
        }
    }
}

/** An event's title with its people's initials in front, flowing with the text. */
@Composable
fun EventLine(
    ev: Event, people: List<PersonUi>, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1,
    /** A start time before the title, in [leadColor], as in the month view. */
    lead: String? = null, leadColor: Color = Color.Unspecified,
) {
    val who = whoOf(ev, people)
    val n = who.size
    val text = buildAnnotatedString {
        if (n > 0) appendInlineContent("who", "·")
        if (lead != null) { pushStyle(androidx.compose.ui.text.SpanStyle(color = leadColor)); append("$lead "); pop() }
        append(ev.title)
    }
    if (n == 0) { BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = maxLines, softWrap = maxLines > 1); return }
    val inline = mapOf(
        "who" to InlineTextContent(Placeholder((1f * n - 0.28f * (n - 1) + 0.38f).em, 1f.em, PlaceholderVerticalAlign.TextCenter)) {
            BoxWithConstraints(Modifier.fillMaxSize()) { Initials(who, maxHeight) }
        },
    )
    BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = maxLines, softWrap = maxLines > 1, inlineContent = inline)
}

/** [FitText] for an event title, with the initials in front at the starting size. */
@Composable
fun FitEventText(ev: Event, people: List<PersonUi>, maxVw: Float, minVw: Float, style: (Float) -> TextStyle, modifier: Modifier = Modifier) {
    val who = whoOf(ev, people)
    if (who.isEmpty()) { FitText(ev.title, maxVw, minVw, style, modifier); return }
    val w = LocalWall.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Initials(who, w.vw(maxVw * 0.78f), Modifier.padding(end = w.vw(maxVw * 0.3f)))
        FitText(ev.title, maxVw, minVw, style, Modifier.weight(1f))
    }
}

/** A colour bar down the left of a card, in the first person's colour. Put it after the card's clip and background. */
@Composable
fun Modifier.whoBar(ev: Event, people: List<PersonUi>): Modifier {
    val p = whoOf(ev, people).firstOrNull() ?: return this
    val bar = LocalWall.current.px(0.32f)
    return drawWithContent {
        drawContent()
        drawRect(p.color, size = Size(bar, size.height))
    }
}
