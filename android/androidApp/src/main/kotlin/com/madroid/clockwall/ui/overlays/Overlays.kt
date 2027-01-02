package com.madroid.clockwall.ui.overlays

import androidx.compose.runtime.mutableStateOf
import com.madroid.clockwall.ui.wall.whoBar
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.events.Labels
import com.madroid.clockwall.todo.TodoItem
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.theme.LocalWall
import com.madroid.clockwall.ui.theme.WallColors
import com.madroid.clockwall.ui.theme.WallIcon
import com.madroid.clockwall.ui.theme.text
import com.madroid.clockwall.ui.wall.Line
import com.madroid.clockwall.ui.wall.hex
import com.madroid.clockwall.ui.wall.tap
import kotlinx.coroutines.delay

enum class Overlay { WEEK, MONTH, TODO, WEATHER, HEALTH, MEALS }

/**
 * A full-screen sheet over the wall. Any touch restarts the 30-second timer; when it runs out the
 * wall comes back by itself, as in the web version.
 */
@Composable
fun OverlaySheet(onClose: () -> Unit, closeAfterMs: Long = 30_000, content: @Composable () -> Unit) {
    var touched by remember { mutableLongStateOf(0L) }
    LaunchedEffect(touched, closeAfterMs) { delay(closeAfterMs); onClose() }
    Box(
        Modifier.fillMaxSize().background(WallColors.sheet).pointerInput(Unit) {
            awaitPointerEventScope { while (true) { awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial); touched++ } }
        }.tap {},   // the sheet takes taps, so nothing on the wall underneath reacts
    ) { content() }
}

@Composable
private fun Header(title: String, sub: String, titleExtra: @Composable () -> Unit = {}, right: @Composable () -> Unit) {
    val w = LocalWall.current
    Row(Modifier.fillMaxWidth().padding(bottom = w.vw(1.6f)), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Line(title, w.text(2.6f, weight = FontWeight.Light)); titleExtra() }
            Line(sub, w.text(1.2f, WallColors.muted), Modifier.padding(top = w.vw(0.3f)))
        }
        right()
    }
}

@Composable
fun SheetButton(label: String, primary: Boolean = false, onClick: () -> Unit) {
    val w = LocalWall.current
    Box(
        Modifier.padding(start = w.vw(0.8f)).clip(RoundedCornerShape(w.vw(0.6f)))
            .background(if (primary) WallColors.mint else WallColors.button).tap(onClick)
            .padding(horizontal = w.vw(1.6f), vertical = w.vw(0.8f)),
    ) { Line(label, w.text(1.2f, if (primary) WallColors.darkMint else WallColors.text, FontWeight.Medium)) }
}

private fun updatedLine(s: WallState): String {
    val u = s.calendarUpdated ?: return "Not downloaded yet"
    val p = s.clock.parts(u)
    val day = if (s.clock.midnight(u) == s.today) "" else "${p.day} ${Labels.MONTHS[p.month.ordinal].take(3)}, "
    return "Updated $day${s.labels.time(u)}"
}

// ---------- Week and month ----------
@Composable
fun WeekOverlay(s: WallState, syncing: Boolean, onSync: () -> Unit, onClose: () -> Unit, startInMonth: Boolean = false) {
    val now = s.clock.parts(s.today)
    val thisMonth = now.year * 12 + now.month.ordinal
    var month by remember { mutableStateOf(startInMonth) }
    var ym by remember { mutableIntStateOf(thisMonth) }
    var picked by remember { mutableLongStateOf(s.today) }
    // The name chips filter to one person: their events, plus the family ones, faded. Resets when the view closes.
    var who by remember { mutableIntStateOf(-1) }
    if (who >= s.people.size) who = -1
    fun mine(e: com.madroid.clockwall.model.Event) = who < 0 || who in e.who
    fun go(to: Int) { ym = to; picked = if (to == thisMonth) s.today else s.clock.ms(to / 12, to % 12, 1) }

    OverlaySheet(onClose, closeAfterMs = if (month) 120_000 else 30_000) {
        val w = LocalWall.current
        val wk = s.week
        Column(Modifier.fillMaxSize().padding(horizontal = w.vw(4f), vertical = w.vw(2.6f))) {
            val mo = if (month) rememberMonth(s, ym) else null
            val whose = if (who >= 0) s.people[who].name + " · " else ""
            val title: String
            val sub: String
            if (mo == null) {
                val a = s.clock.parts(wk.days[0].start)
                val b = s.clock.parts(wk.days[6].start)
                val range = if (a.month == b.month) "${a.day} – ${b.day} ${Labels.MONTHS[b.month.ordinal]}"
                else "${a.day} ${Labels.MONTHS[a.month.ordinal].take(3)} – ${b.day} ${Labels.MONTHS[b.month.ordinal].take(3)}"
                val n = wk.upcoming.count(::mine)
                title = "This week"
                sub = "$range · $whose$n ${if (n == 1) "event" else "events"} · ${updatedLine(s)}"
            } else {
                val n = mo.eventsInMonth(::mine).size
                title = "${Labels.MONTHS[mo.month0]} ${mo.year}"
                sub = "$whose$n ${if (n == 1) "event" else "events"} · ${updatedLine(s)}"
            }
            Header(title, sub, titleExtra = {
                Tabs(month) { m -> month = m; if (m) go(thisMonth) }
            }) {
                if (month) {
                    SheetButton("‹") { go(ym - 1) }
                    SheetButton("Today") { go(thisMonth) }
                    SheetButton("›") { go(ym + 1) }
                    Spacer(Modifier.width(w.vw(1.2f)))
                }
                SheetButton(if (syncing) "Syncing…" else "Sync", onClick = onSync)
                SheetButton("Close", primary = true, onClick = onClose)
            }
            if (s.people.isNotEmpty()) {
                Row(Modifier.padding(top = w.vw(0.2f), bottom = w.vw(1f))) {
                    for (i in -1 until s.people.size) {
                        val on = i == who
                        val p = s.people.getOrNull(i)
                        Row(
                            Modifier.padding(end = w.vw(0.7f)).clip(RoundedCornerShape(w.vw(2f)))
                                .then(if (on) Modifier.background(p?.color ?: WallColors.mint) else Modifier.border(1.dp, WallColors.border, RoundedCornerShape(w.vw(2f))))
                                .tap { who = i }.padding(start = w.vw(if (p == null) 1f else 0.4f), end = w.vw(1f), top = w.vw(0.35f), bottom = w.vw(0.35f)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (p != null) com.madroid.clockwall.ui.wall.Initials(listOf(p), w.vw(1.8f), Modifier.padding(end = w.vw(0.5f)))
                            Line(p?.name ?: "Everyone", w.text(1.1f, if (on) WallColors.darkMint else WallColors.text, if (on) FontWeight.Medium else FontWeight.Normal))
                        }
                    }
                }
            }
            if (mo != null) MonthBody(s, mo, picked, ::mine) { picked = it }
            else Row(Modifier.weight(1f).fillMaxWidth()) {
                wk.days.forEachIndexed { i, d ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().padding(start = if (i == 0) 0.dp else w.vw(0.7f))
                            .clip(RoundedCornerShape(w.vw(0.8f))).background(if (i == 0) com.madroid.clockwall.ui.common.C.x.accentWash else com.madroid.clockwall.ui.common.C.x.tileFaint)
                            .verticalScroll(rememberScrollState()).padding(w.vw(0.9f)),
                    ) {
                        Line(if (i == 0) "Today" else Labels.DAYS[s.clock.weekday(d.start)].take(3) + " ${s.clock.parts(d.start).day}",
                            w.text(1.3f, weight = FontWeight.SemiBold), Modifier.padding(bottom = w.vw(0.6f)))
                        if (d.events.isEmpty()) Line("Nothing planned", w.text(1.05f, WallColors.muted))
                        d.events.forEach { e ->
                            if (!mine(e) && e.who.isNotEmpty()) return@forEach      // someone else's: hidden while filtered
                            EventCard(s, e, mine(e))
                        }
                    }
                }
            }
            Line("Goes back to the photo wall by itself after ${if (month) "2 minutes" else "30 seconds"}.", w.text(1f, WallColors.muted), Modifier.padding(top = w.vw(1.2f)))
        }
    }
}

/** Week | Month, next to the title. */
@Composable
private fun Tabs(month: Boolean, onPick: (Boolean) -> Unit) {
    val w = LocalWall.current
    val shape = RoundedCornerShape(w.vw(0.75f))
    Row(Modifier.padding(start = w.vw(1.4f)).clip(shape).border(1.dp, WallColors.border, shape)) {
        for ((label, m) in listOf("Week" to false, "Month" to true)) {
            val on = m == month
            Box(Modifier.then(if (on) Modifier.background(WallColors.mint) else Modifier).tap { onPick(m) }.padding(horizontal = w.vw(1.3f), vertical = w.vw(0.45f))) {
                Line(label, w.text(1.1f, if (on) WallColors.darkMint else WallColors.text, if (on) FontWeight.Medium else FontWeight.Normal))
            }
        }
    }
}

// ---------- To-do ----------
@Composable
fun TodoOverlay(s: WallState, onToggle: (String) -> Unit, onClose: () -> Unit) = OverlaySheet(onClose) {
    val w = LocalWall.current
    val td = s.todo
    Column(Modifier.fillMaxSize().padding(horizontal = w.vw(4f), vertical = w.vw(2.6f))) {
        Header("To-do", "${td.open.size} left · tick things off as you go") {
            SheetButton("Close", primary = true, onClick = onClose)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (td.open.isEmpty()) Line("Nothing left to do.", w.text(1.8f, WallColors.muted), Modifier.padding(vertical = w.vw(1f)))
            TwoColumns(td.open) { TodoRow(it, false, onToggle) }
            if (td.done.isNotEmpty()) {
                Line("Done · hides 24 hours after ticking", w.text(1.15f, WallColors.muted), Modifier.padding(top = w.vw(1.6f), bottom = w.vw(0.6f)))
                TwoColumns(td.done) { TodoRow(it, true, onToggle) }
            }
        }
        Line("Add items in Google Calendar: an event called To-do, one item per line in its description. " +
            "Ticks are kept on this tablet. Goes back to the photo wall after 30 seconds.",
            w.text(1f, WallColors.muted), Modifier.padding(top = w.vw(1.2f)), maxLines = 2)
    }
}

@Composable
private fun TwoColumns(items: List<TodoItem>, row: @Composable (TodoItem) -> Unit) {
    val w = LocalWall.current
    items.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.fillMaxWidth(0.485f)) { row(pair[0]) }
            if (pair.size > 1) Box(Modifier.weight(1f).padding(start = w.vw(1.5f))) { row(pair[1]) }
        }
    }
}

@Composable
private fun TodoRow(item: TodoItem, done: Boolean, onToggle: (String) -> Unit) {
    val w = LocalWall.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = w.vw(0.3f)).clip(RoundedCornerShape(w.vw(0.7f))).background(com.madroid.clockwall.ui.common.C.x.tile)
            .tap { onToggle(item.key) }.padding(horizontal = w.vw(1.2f), vertical = w.vw(1f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ring = Modifier.size(w.vw(2.2f)).clip(CircleShape)
        if (done) Box(ring.background(WallColors.mint), contentAlignment = Alignment.Center) { WallIcon("tick", w.vw(1.6f), WallColors.darkMint, 2.4f) }
        else Box(ring.border(w.vw(0.18f), WallColors.mint, CircleShape))
        Spacer(Modifier.width(w.vw(1.2f)))
        Line(item.text, w.text(1.7f, if (done) WallColors.doneText else WallColors.text).let {
            if (done) it.copy(textDecoration = TextDecoration.LineThrough) else it
        }, maxLines = 2)
    }
}

// ---------- Weather ----------
@Composable
fun WeatherOverlay(s: WallState, onClose: () -> Unit) = OverlaySheet(onClose) {
    val w = LocalWall.current
    val v = s.weatherView
    Column(Modifier.fillMaxSize().padding(horizontal = w.vw(4f), vertical = w.vw(2.6f))) {
        Header("Weather" + (v?.place?.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: ""), v?.updatedText ?: "No forecast yet") {
            SheetButton("Close", primary = true, onClick = onClose)
        }
        if (v == null) {
            Line("Set your location in Settings and the forecast downloads with the calendar.", w.text(1.6f, WallColors.muted))
            return@Column
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            v.now?.let { n ->
                WallIcon(n.icon, w.vw(6f))
                BasicText("${n.temp}°", Modifier.padding(start = w.vw(1.4f)), w.text(7f, weight = FontWeight.Light, lineHeight = 1f))
            }
            Column(Modifier.padding(start = w.vw(2f)).weight(1f)) {
                Line(v.nowLine, w.text(1.8f))
                v.air?.let { aq ->
                    Row(Modifier.padding(top = w.vw(0.5f)), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(w.vw(1f)).clip(CircleShape).background(hex(aq.category.color)))
                        Line("AQI ${aq.aqi} · ${aq.category.name}", w.text(1.4f), Modifier.padding(start = w.vw(0.6f)))
                    }
                }
                s.rain?.let { Line(it, w.text(1.4f, WallColors.rain), Modifier.padding(top = w.vw(0.4f))) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = w.vw(1.6f))) {
            v.tiles.forEachIndexed { i, t ->
                Column(
                    Modifier.weight(1f).padding(start = if (i == 0) 0.dp else w.vw(0.8f)).clip(RoundedCornerShape(w.vw(0.8f)))
                        .background(com.madroid.clockwall.ui.common.C.x.weekTile).padding(w.vw(1f)),
                ) {
                    Line(t.label, w.text(1f, WallColors.muted))
                    Line(t.value, w.text(1.5f), Modifier.padding(top = w.vw(0.3f)))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = w.vw(1.6f))) {
            v.hours.forEach { h ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Line(h.label, w.text(1.05f, WallColors.muted))
                    WallIcon(h.icon, w.vw(2.6f), modifier = Modifier.padding(vertical = w.vw(0.4f)))
                    Line(h.temp?.let { "$it°" } ?: "–", w.text(1.4f))
                    Line(h.rainChance?.let { "$it%" } ?: " ", w.text(1f, WallColors.rain))
                }
            }
        }
        Box(Modifier.padding(vertical = w.vw(1.2f)).fillMaxWidth().height(1.dp).background(WallColors.line2))
        Row(Modifier.fillMaxWidth()) {
            v.days.forEach { d ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Line(d.label, w.text(1.1f, weight = FontWeight.Medium))
                    WallIcon(d.icon, w.vw(2.4f), modifier = Modifier.padding(vertical = w.vw(0.4f)))
                    Row {
                        Line(d.max?.let { "$it°" } ?: "–", w.text(1.3f))
                        Line(d.min?.let { " $it°" } ?: "", w.text(1.3f, WallColors.muted))
                    }
                    Line(d.rainChance?.takeIf { it >= 20 }?.let { "Rain $it%" } ?: " ", w.text(0.95f, WallColors.rain))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Line("Weather data by Open-Meteo.com · Goes back to the photo wall after 30 seconds.", w.text(1f, WallColors.muted))
    }
}
