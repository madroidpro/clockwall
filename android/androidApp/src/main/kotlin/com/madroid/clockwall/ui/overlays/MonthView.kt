package com.madroid.clockwall.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.madroid.clockwall.events.Labels
import com.madroid.clockwall.events.Month
import com.madroid.clockwall.events.MonthDay
import com.madroid.clockwall.model.Event
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.theme.LocalWall
import com.madroid.clockwall.ui.theme.WallColors
import com.madroid.clockwall.ui.theme.text
import com.madroid.clockwall.ui.wall.EventLine
import com.madroid.clockwall.ui.wall.Line
import com.madroid.clockwall.ui.wall.tap
import com.madroid.clockwall.ui.wall.whoBar

/*
 * The month view, as renderMonth() in the web version: whole weeks, Monday first, a few events a day with
 * "+N more", and the picked day's events in full on the right. Any month the calendar files hold can be shown.
 */

/** Works out month [ym] (year × 12 + month) from the whole calendar files, once per month and download. */
@Composable
internal fun rememberMonth(s: WallState, ym: Int): Month = remember(s.source, ym, s.clock) {
    val src = s.source
    if (src == null) Month.build(emptyList(), ym / 12, ym % 12, s.clock) else Month.load(src, ym / 12, ym % 12, s.clock)
}

@Composable
internal fun ColumnScope.MonthBody(s: WallState, mo: Month, selected: Long, mine: (Event) -> Boolean, onPick: (Long) -> Unit) {
    val w = LocalWall.current
    val per = when { mo.weeks >= 6 -> 2; mo.weeks == 5 -> 3; else -> 4 }
    Row(Modifier.weight(1f).fillMaxWidth()) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().padding(bottom = w.vw(0.3f))) {
                for (i in 0 until 7) Line(Labels.DAYS[(i + 1) % 7].take(3), w.text(1f, WallColors.muted), Modifier.weight(1f).padding(start = w.vw(0.7f)))
            }
            for (wk in 0 until mo.weeks) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (i in 0 until 7) {
                        val d = mo.days[wk * 7 + i]
                        DayCell(s, d, d.start == selected, per, mine, Modifier.weight(1f).fillMaxHeight()) { onPick(d.start) }
                    }
                }
            }
        }
        val day = mo.days.firstOrNull { it.start == selected } ?: mo.days.first()
        DayPanel(s, day, mine, Modifier.padding(start = w.vw(1.2f)).width(w.vw(22f)).fillMaxHeight())
    }
}

@Composable
private fun DayCell(s: WallState, d: MonthDay, picked: Boolean, per: Int, mine: (Event) -> Boolean, modifier: Modifier, onTap: () -> Unit) {
    val w = LocalWall.current
    val list = d.events.filter { mine(it) || it.who.isEmpty() }   // someone else's: hidden while filtered
    val fit = if (list.size > per) per - 1 else list.size
    val shape = RoundedCornerShape(w.vw(0.6f))
    Column(
        modifier.padding(w.vw(0.18f)).alpha(if (d.inMonth) 1f else 0.38f).clip(shape).background(com.madroid.clockwall.ui.common.C.x.dayCell)
            .then(if (picked) Modifier.border(w.vw(0.16f), WallColors.mint, shape) else Modifier)
            .tap(onTap).testTag("day-${s.clock.parts(d.start).day}-${if (d.inMonth) "in" else "out"}")
            .padding(horizontal = w.vw(0.5f), vertical = w.vw(0.4f)),
    ) {
        val n = s.clock.parts(d.start).day.toString()
        if (d.start == s.today) {
            Box(Modifier.clip(RoundedCornerShape(w.vw(1f))).background(WallColors.mint).padding(horizontal = w.vw(0.45f))) {
                Line(n, w.text(1.05f, WallColors.darkMint, FontWeight.SemiBold))
            }
        } else Line(n, w.text(1.05f, if (d.start < s.today) WallColors.muted else WallColors.text))
        for (e in list.take(fit)) {
            val time = if (!e.allDay && e.start >= d.start) s.labels.shortTime(e.start) else null
            EventLine(
                e, s.people, w.text(0.92f, if (e.allDay) WallColors.darkMint else WallColors.text),
                Modifier.padding(top = w.vw(0.12f)).fillMaxWidth().alpha(if (mine(e)) 1f else 0.4f).clip(RoundedCornerShape(w.vw(0.3f)))
                    .then(if (e.allDay) Modifier.background(com.madroid.clockwall.ui.common.C.x.accentChip) else Modifier).padding(horizontal = w.vw(0.3f)),
                lead = time, leadColor = WallColors.mint,
            )
        }
        if (list.size > fit) Line("+${list.size - fit} more", w.text(0.85f, WallColors.muted), Modifier.padding(start = w.vw(0.3f), top = w.vw(0.1f)))
    }
}

@Composable
private fun DayPanel(s: WallState, d: MonthDay, mine: (Event) -> Boolean, modifier: Modifier) {
    val w = LocalWall.current
    val p = s.clock.parts(d.start)
    val diff = s.clock.dayDiff(d.start, s.today)
    Column(modifier.clip(RoundedCornerShape(w.vw(0.9f))).background(com.madroid.clockwall.ui.common.C.x.tile).verticalScroll(rememberScrollState()).padding(w.vw(1.1f))) {
        Line((if (diff == 0) "Today · " else if (diff == 1) "Tomorrow · " else "") + Labels.DAYS[s.clock.weekday(d.start)] + " ${p.day} " + Labels.MONTHS[p.month.ordinal],
            w.text(1.3f, weight = FontWeight.SemiBold), Modifier.padding(bottom = w.vw(0.9f)))
        val list = d.events.filter { mine(it) || it.who.isEmpty() }
        if (list.isEmpty()) Line("Nothing planned", w.text(1.05f, WallColors.muted))
        list.forEach { EventCard(s, it, mine(it)) }
    }
}

/** An event as a card, in the week view's columns and the month view's day panel. */
@Composable
internal fun EventCard(s: WallState, e: Event, isMine: Boolean) {
    val w = LocalWall.current
    Column(
        Modifier.padding(bottom = w.vw(0.6f)).fillMaxWidth().alpha(if (isMine) 1f else 0.35f).clip(RoundedCornerShape(w.vw(0.6f)))
            .background(if (e.allDay) com.madroid.clockwall.ui.common.C.x.accentChipSoft else com.madroid.clockwall.ui.common.C.x.eventChip)
            .whoBar(e, s.people).padding(w.vw(0.7f)),
    ) {
        Line(if (e.allDay) "All day" else s.labels.range(e), w.text(0.95f, WallColors.mint))
        EventLine(e, s.people, w.text(1.15f), maxLines = 3)
    }
}
