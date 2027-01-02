package com.madroid.clockwall.ui.wall

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.events.Labels
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.theme.LocalWall
import com.madroid.clockwall.ui.theme.WallColors
import com.madroid.clockwall.ui.theme.WallIcon
import com.madroid.clockwall.ui.theme.text
import com.madroid.clockwall.weather.Weather

private val CARD = Color(0x12FFFFFF)        // rgba(255,255,255,.07)
private val TODAY_COL = Color(0x24A8D8CC)   // rgba(168,216,204,.14)

// ---------- A: bottom band ----------
@Composable
fun BoxScope.LayoutA(s: WallState, a: WallActions) {
    val w = LocalWall.current
    if (s.week.hasWeather) WeatherCard(s, a, Modifier.align(Alignment.TopStart).padding(start = w.vw(5f), top = w.vw(2.9f)))
    val band = s.hasEvents || s.todo.show || s.meals.next != null
    Column(Modifier.align(Alignment.BottomStart).padding(start = w.vw(4.7f), bottom = w.vw(if (band) 13.3f else 4f))) {
        ClockText(s, 13.9f, 2.5f, 0.4f, 0.6f)
        CountdownChips(s, Modifier.padding(top = w.vw(1.3f), start = w.vw(0.6f)))
    }
    if (band) Band(s, a, Modifier.align(Alignment.BottomStart))
}

@Composable
private fun Band(s: WallState, a: WallActions, modifier: Modifier) {
    val w = LocalWall.current
    val wk = s.week
    // The meal card and the to-do card each take an event's place.
    val maxEv = 4 - (if (s.todo.show) 1 else 0) - (if (s.meals.next != null) 1 else 0)
    Row(
        modifier.fillMaxWidth().height(w.vw(10.8f)).testTag(Tags.PANEL).panel(s.night).tap(a::openWeek)
            .padding(horizontal = w.vw(5f), vertical = w.vw(1.6f)),
    ) {
        Column(Modifier.width(w.vw(9.6f)).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            Line("This week", w.text(1.1f, WallColors.muted))
            Line("${wk.upcoming.size} ${if (wk.upcoming.size == 1) "event" else "events"}", w.text(2.2f, weight = FontWeight.Light))
        }
        val card = Modifier.weight(1f).fillMaxHeight().padding(start = w.vw(1f))
        com.madroid.clockwall.ui.meals.MealCard(s, a::openMeals, card)
        if (s.todo.show) {
            Column(
                card.clip(RoundedCornerShape(w.vw(0.75f))).background(CARD)
                    .border(1.dp, Color(0x73A8D8CC), RoundedCornerShape(w.vw(0.75f)))
                    .tap(a::openTodo).padding(horizontal = w.vw(1.3f), vertical = w.vw(1f)),
                verticalArrangement = Arrangement.Center,
            ) {
                Line(s.todo.label, w.text(1.1f, WallColors.mint))
                Spacer(Modifier.height(w.vw(0.3f)))
                TodoLine(s.todo.open[0].text, 1.6f)
            }
        }
        for (ev in wk.upcoming.take(maxEv)) {
            Column(
                card.clip(RoundedCornerShape(w.vw(0.75f))).background(CARD).whoBar(ev, s.people).padding(horizontal = w.vw(1.3f), vertical = w.vw(1f)),
                verticalArrangement = Arrangement.Center,
            ) {
                Line(s.labels.shortDay(maxOf(ev.start, wk.today), wk.today) + " · " + s.labels.whenText(ev, wk.now), w.text(1.1f, WallColors.mint))
                EventLine(ev, s.people, w.text(1.7f), Modifier.padding(top = w.vw(0.3f)))
            }
        }
        Column(
            Modifier.padding(start = w.vw(1f)).width(w.vw(7.9f)).fillMaxHeight()
                .border(1.dp, WallColors.border, RoundedCornerShape(w.vw(0.75f))),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (wk.upcoming.size > maxEv) Line("+${wk.upcoming.size - maxEv} more", w.text(1.45f))
            Line("See week", w.text(1f, WallColors.mint), Modifier.padding(top = w.vw(0.3f)))
        }
    }
}

// ---------- B: next up only ----------
@Composable
fun BoxScope.LayoutB(s: WallState, a: WallActions) {
    val w = LocalWall.current
    if (s.week.hasWeather) WeatherCard(s, a, Modifier.align(Alignment.TopStart).padding(start = w.vw(5f), top = w.vw(2.9f)))
    Column(Modifier.align(Alignment.BottomStart).padding(start = w.vw(4.7f), bottom = w.vw(4.1f))) {
        ClockText(s, 15.4f, 2.6f, 0.4f, 0.6f)
        CountdownChips(s, Modifier.padding(top = w.vw(1.3f), start = w.vw(0.6f)))
        Row(verticalAlignment = Alignment.Top) {
            if (s.hasEvents) NextCard(s, a)
            if (s.todo.show) SmallTodoB(s, a)
        }
    }
}

@Composable
private fun NextCard(s: WallState, a: WallActions) {
    val w = LocalWall.current
    val wk = s.week
    val nx = wk.nextEvent() ?: return
    val day = maxOf(nx.start, wk.today)
    val p = s.clock.parts(day)
    Row(
        Modifier.padding(top = w.vw(1.9f), start = w.vw(0.6f)).testTag(Tags.PANEL).panel(s.night, w.vw(0.9f)).tap(a::openWeek)
            .padding(start = w.vw(1.2f), end = w.vw(1.6f), top = w.vw(1f), bottom = w.vw(1f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.size(w.vw(4f)).clip(RoundedCornerShape(w.vw(0.75f))).background(WallColors.mint),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(Labels.DAYS[s.clock.weekday(day)].take(3).uppercase(), style = w.text(0.9f, WallColors.darkMint, FontWeight.SemiBold, 1.1f))
            BasicText("${p.day}", style = w.text(1.6f, WallColors.darkMint, FontWeight.SemiBold, 1.1f))
        }
        Column(Modifier.padding(start = w.vw(1.3f))) {
            val kick = if (nx.start >= wk.now) {
                "Next up · " + s.labels.day(day, wk.today) + (if (nx.allDay) ", all day" else ", " + s.labels.time(nx.start))
            } else if (nx.allDay) "Today, all day" else "Now · until " + s.labels.time(nx.end)
            Line(kick, w.text(1.1f, WallColors.mint))
            EventLine(nx, s.people, w.text(1.9f), Modifier.widthIn(max = w.vw(if (s.todo.show) 22f else 34f)))
        }
        val rest = wk.upcoming.size - 1
        Box(Modifier.padding(start = w.vw(1.5f)).width(1.dp).height(w.vw(3.2f)).background(WallColors.line2))
        BasicText(
            if (rest > 0) "$rest more this week" else "See the week",
            Modifier.padding(start = w.vw(1.3f)).widthIn(max = w.vw(7f)), w.text(1.15f, WallColors.muted),
        )
    }
}

@Composable
private fun SmallTodoB(s: WallState, a: WallActions) {
    val w = LocalWall.current
    val td = s.todo
    Row(
        Modifier.padding(top = w.vw(1.9f), start = w.vw(1f)).widthIn(max = w.vw(26f)).panel(s.night, w.vw(0.9f)).tap(a::openTodo)
            .padding(horizontal = w.vw(1.6f), vertical = w.vw(1f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WallIcon("list", w.vw(2.6f), WallColors.mint)
        Spacer(Modifier.width(w.vw(1.1f)))
        Column {
            Line(td.label, w.text(1.1f, WallColors.mint))
            Line(td.open[0].text + (if (td.open.size > 1) "  +${td.open.size - 1}" else ""), w.text(1.9f))
        }
    }
}

// ---------- C: week strip with weather ----------
@Composable
fun BoxScope.LayoutC(s: WallState, a: WallActions) {
    val w = LocalWall.current
    Column(Modifier.align(Alignment.TopStart).padding(start = w.vw(4.7f), top = w.vw(2.6f))) {
        ClockText(s, 12.4f, 2.5f, 0.6f, 0.4f, dateColor = WallColors.dateOnC, besideTime = {
            Column(Modifier.tap(a::openWeather)) {
                val cur = s.week.current
                if (s.week.hasWeather && cur != null) {
                    BasicText("${cur.temp}°", Modifier.testTag(Tags.WEATHER), w.text(3.2f, weight = FontWeight.Light, lineHeight = 1f))
                    Line(cur.text, w.text(1.3f), Modifier.padding(top = w.vw(0.4f)))
                }
                Extras(s, Modifier.padding(top = w.vw(0.7f)))
            }
        })
        CountdownChips(s, Modifier.padding(top = w.vw(1.3f), start = w.vw(0.6f)))
    }
    if (s.todo.show) {
        val td = s.todo
        Column(
            Modifier.align(Alignment.TopEnd).padding(end = w.vw(5f), top = w.vw(5.2f)).width(w.vw(27f)).testTag(Tags.PANEL)
                .panel(s.night, w.vw(0.9f)).tap(a::openTodo).padding(horizontal = w.vw(1.6f), vertical = w.vw(1.3f)),
        ) {
            Line(td.label, w.text(1.15f, WallColors.mint), Modifier.padding(bottom = w.vw(0.5f)))
            td.open.take(3).forEach { TodoLine(it.text, 1.5f) }
            if (td.open.size > 3) Line("+${td.open.size - 3} more · tap to see", w.text(1f, WallColors.muted), Modifier.padding(top = w.vw(0.4f)))
        }
    }
    if (s.settings.showEvents || s.week.hasWeather) Strip(s, a, Modifier.align(Alignment.BottomStart))
}

@Composable
private fun Strip(s: WallState, a: WallActions, modifier: Modifier) {
    val w = LocalWall.current
    val wk = s.week
    Row(
        modifier.fillMaxWidth().height(w.vw(19.6f)).testTag(Tags.PANEL).panel(s.night).tap(a::openWeek)
            .padding(start = w.vw(5f), end = w.vw(5f), top = w.vw(1.5f), bottom = w.vw(1.6f)),
    ) {
        wk.days.forEachIndexed { i, d ->
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(start = if (i == 0) w.vw(0f) else w.vw(0.75f))
                    .clip(RoundedCornerShape(w.vw(0.75f))).background(if (i == 0) TODAY_COL else Color.Transparent).padding(w.vw(0.9f)),
            ) {
                Row {
                    BasicText(if (i == 0) "Today" else Labels.DAYS[s.clock.weekday(d.start)].take(3) + " ", style = w.text(1.2f, weight = FontWeight.SemiBold))
                    if (i > 0) BasicText("${s.clock.parts(d.start).day}", style = w.text(1.2f, WallColors.muted))
                }
                val wx = d.weather
                if (s.settings.showWeather && wx != null) {
                    Row(Modifier.padding(vertical = w.vw(0.5f)), verticalAlignment = Alignment.CenterVertically) {
                        WallIcon(Weather.wmo(wx.code, null).icon, w.vw(2f))
                        Spacer(Modifier.width(w.vw(0.5f)))
                        BasicText("${wx.max}° ", style = w.text(1.2f))
                        BasicText("${wx.min}°", Modifier.padding(start = w.vw(0.3f)), w.text(1.2f, WallColors.muted))
                    }
                    val rain = wx.rainChance
                    if (rain != null && rain >= 20) Line("Rain ${Math.round(rain)}%", w.text(0.95f, WallColors.rain))
                }
                if (s.settings.showEvents) {
                    d.events.take(2).forEach { e ->
                        Column(Modifier.padding(top = w.vw(0.5f))) {
                            Line(s.labels.whenText(e, wk.now), w.text(0.95f, WallColors.mint))
                            EventLine(e, s.people, w.text(1.2f))
                        }
                    }
                    if (d.events.size > 2) Line("+${d.events.size - 2} more", w.text(0.95f, WallColors.muted), Modifier.padding(top = w.vw(0.4f)))
                    if (d.events.isEmpty()) Line("Free", w.text(1.1f, WallColors.muted), Modifier.padding(top = w.vw(0.5f)))
                }
            }
        }
    }
}

// ---------- D: left info column ----------
@Composable
fun BoxScope.LayoutD(s: WallState, a: WallActions) {
    val w = LocalWall.current
    val wk = s.week
    Column(
        Modifier.align(Alignment.TopStart).fillMaxHeight().width(w.vw(32.2f)).testTag(Tags.PANEL).panel(s.night)
            .padding(horizontal = w.vw(3.2f), vertical = w.vw(2.9f)),
    ) {
        val t = wk.days[0].weather
        val cur = wk.current
        if (s.week.hasWeather && (cur != null || t != null)) {
            Row(Modifier.testTag(Tags.WEATHER).tap(a::openWeather), verticalAlignment = Alignment.CenterVertically) {
                WallIcon(cur?.icon ?: Weather.wmo(t!!.code, null).icon, w.vw(2.5f))
                Spacer(Modifier.width(w.vw(0.9f)))
                if (cur != null) BasicText("${cur.temp}°", Modifier.padding(end = w.vw(0.9f)), w.text(2.2f, weight = FontWeight.Light))
                Line((cur?.text ?: Weather.wmo(t!!.code, null).text) + (t?.let { " · ${it.max}° / ${it.min}°" } ?: ""), w.text(1.2f, WallColors.muted))
            }
        }
        Extras(s, Modifier.padding(top = w.vw(0.8f)))
        Box(Modifier.padding(top = w.vw(1.3f))) { ClockText(s, 9.7f, 1.9f, 0.4f, 0.3f, shadow = false) }
        CountdownChips(s, Modifier.padding(top = w.vw(1.3f)), fill = true)
        val td = s.todo
        if (td.show) {
            Column(
                Modifier.padding(top = w.vw(1.3f)).fillMaxWidth().clip(RoundedCornerShape(w.vw(0.8f))).background(Color(0x0FFFFFFF))
                    .tap(a::openTodo).padding(horizontal = w.vw(1.2f), vertical = w.vw(1f)),
            ) {
                Line(td.label, w.text(1.1f, WallColors.mint), Modifier.padding(bottom = w.vw(0.3f)))
                td.open.take(3).forEach { TodoLine(it.text, 1.4f) }
                if (td.open.size > 3) Line("+${td.open.size - 3} more", w.text(1f, WallColors.muted), Modifier.padding(top = w.vw(0.3f)))
            }
        }
        if (s.settings.showEvents) Agenda(s, a)
    }
}

@Composable
private fun Agenda(s: WallState, a: WallActions) {
    val w = LocalWall.current
    val wk = s.week
    Column(Modifier.fillMaxWidth().tap(a::openWeek)) {
        Box(Modifier.padding(top = w.vw(1.6f), bottom = w.vw(0.3f)).fillMaxWidth().height(1.dp).background(WallColors.line2))
        if (wk.upcoming.isEmpty()) {
            Line("Nothing planned this week", w.text(1.3f, WallColors.muted), Modifier.padding(top = w.vw(1f)))
            return@Column
        }
        val rows = (if (s.countdowns.isNotEmpty()) 4 else 6) - (if (s.todo.show) 2 else 0)
        var lastDay: String? = null
        var shown = 0
        for (ev in wk.upcoming) {
            if (shown >= rows) break
            val day = s.labels.day(maxOf(ev.start, wk.today), wk.today)
            if (day != lastDay) {
                Line(day, w.text(1.1f, WallColors.mint), Modifier.padding(top = w.vw(1f), bottom = w.vw(0.15f)))
                lastDay = day
            }
            Row(Modifier.fillMaxWidth().padding(vertical = w.vw(0.45f)), verticalAlignment = Alignment.Bottom) {
                Line(s.labels.whenText(ev, wk.now), w.text(1f, WallColors.muted), Modifier.width(w.vw(5.1f)))
                EventLine(ev, s.people, w.text(1.45f), Modifier.weight(1f))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(WallColors.line))
            shown++
        }
        Line(
            if (wk.upcoming.size > shown) "+${wk.upcoming.size - shown} more this week" else "Tap to see the week",
            w.text(1f, WallColors.muted), Modifier.padding(top = w.vw(0.9f)),
        )
    }
}
