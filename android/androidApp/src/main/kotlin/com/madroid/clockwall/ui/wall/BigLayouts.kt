package com.madroid.clockwall.ui.wall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.madroid.clockwall.air.AirQuality
import com.madroid.clockwall.events.Countdowns
import com.madroid.clockwall.events.Labels
import com.madroid.clockwall.model.DAY_MS
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.theme.LocalWall
import com.madroid.clockwall.ui.theme.WallColors
import com.madroid.clockwall.ui.theme.WallIcon
import com.madroid.clockwall.ui.theme.text
import com.madroid.clockwall.weather.Weather
import kotlinx.coroutines.delay

private val BPN = Color(0x99080E13)   // rgba(8,14,19,.6)
private val BDK = Color(0xCC080E13)   // rgba(8,14,19,.8)

@Composable
private fun Modifier.bpn() = clip(RoundedCornerShape(LocalWall.current.vw(1.4f))).background(BPN)

@Composable
private fun Modifier.bdk() = clip(RoundedCornerShape(LocalWall.current.vw(1.6f))).background(BDK)

/** The weather block of layouts E and F: icon and temperature, then the rain alert and a bad AQI. */
@Composable
private fun WeatherBlock(s: WallState, a: WallActions, tempVw: Float, iconVw: Float, lineVw: Float, modifier: Modifier) {
    val w = LocalWall.current
    val t = s.week.days[0].weather
    val cur = s.week.current
    if (!s.week.hasWeather || (cur == null && t == null)) return
    Column(modifier.testTag(Tags.WEATHER).bpn().tap(a::openWeather).padding(start = w.vw(2f), end = w.vw(2f), top = w.vw(1.3f), bottom = w.vw(1.4f))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WallIcon(cur?.icon ?: Weather.wmo(t!!.code, null).icon, w.vw(iconVw))
            BasicText("${cur?.temp ?: t!!.max}°", Modifier.padding(start = w.vw(1.3f)), w.text(tempVw, weight = FontWeight.Light, lineHeight = 1f))
        }
        s.rainShort?.let { r ->
            Row(Modifier.padding(top = w.vw(0.9f)), verticalAlignment = Alignment.CenterVertically) {
                WallIcon("rain", w.vw(lineVw), WallColors.blue)
                Line(r, w.text(lineVw, WallColors.blue), Modifier.padding(start = w.vw(0.8f)))
            }
        }
        s.airBad?.let { AqLine(it, lineVw, Modifier.padding(top = w.vw(0.7f))) }
    }
}

@Composable
private fun AqLine(aq: AirQuality, lineVw: Float, modifier: Modifier) {
    val w = LocalWall.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(end = w.vw(0.9f)).size(w.vw(1.6f)).clip(CircleShape).background(hex(aq.category.color)))
        Line("AQI ${aq.aqi} · ${aq.category.name}", w.text(lineVw))
    }
}

private fun moreText(n: Int, tail: String) = if (n > 1) "+${n - 1} more this week$tail" else "Tap to see the week"

// ---------- E: one big next-up ----------
@Composable
fun BoxScope.LayoutE(s: WallState, a: WallActions) {
    val w = LocalWall.current
    WeatherBlock(s, a, 7f, 5.3f, 2.8f, Modifier.align(Alignment.TopStart).padding(start = w.vw(4.7f), top = w.vw(3.2f)))
    Box(Modifier.align(Alignment.BottomStart).padding(start = w.vw(4.4f), bottom = w.vw(3.8f))) {
        ClockText(s, 19.8f, 3.66f, 1f, 0.7f, WallColors.dateOnBig, big = true, tightTime = true)
    }
    val td = s.todo
    if (td.show) {
        Row(
            Modifier.align(Alignment.BottomEnd).padding(end = w.vw(4.4f), bottom = w.vw(5f)).width(w.vw(45.4f)).height(w.vw(6.6f))
                .testTag(Tags.PANEL).bdk().tap(a::openTodo).padding(horizontal = w.vw(2.6f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WallIcon("list", w.vw(3.4f), WallColors.mint)
            Line("To-do · ${td.open.size}", w.text(2.6f, WallColors.mint), Modifier.padding(start = w.vw(1.3f), end = w.vw(1.6f)))
            Line(td.open[0].text, w.text(2.6f), Modifier.weight(1f))
        }
    }
    val nx = if (s.settings.showEvents) s.week.nextEvent() else null
    if (nx != null) {
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = w.vw(4.4f), bottom = w.vw(if (td.show) 13.2f else 5f)).width(w.vw(45.4f))
                .testTag(Tags.PANEL).bdk().tap(a::openWeek).padding(start = w.vw(2.6f), end = w.vw(2.6f), top = w.vw(2f), bottom = w.vw(2.2f)),
        ) {
            Line(s.week.nextKicker(nx, s.labels), w.text(2.9f, WallColors.mint))
            EventLine(nx, s.people, w.text(5.9f, lineHeight = 1.15f), Modifier.padding(top = w.vw(0.4f)), maxLines = 2)
            Line(moreText(s.week.upcoming.size, " · tap to see"), w.text(2.2f, WallColors.bigMuted), Modifier.padding(top = w.vw(1f)))
        }
    }
}

// ---------- F: big list, three events ----------
@Composable
fun BoxScope.LayoutF(s: WallState, a: WallActions) {
    val w = LocalWall.current
    val wk = s.week
    WeatherBlock(s, a, 6.4f, 4.7f, 2.6f, Modifier.align(Alignment.TopStart).padding(start = w.vw(4.7f), top = w.vw(3.2f)))
    Box(Modifier.align(Alignment.BottomStart).padding(start = w.vw(4.4f), bottom = w.vw(4.1f))) {
        ClockText(s, 16.8f, 3.37f, 1f, 0.6f, WallColors.dateOnBig, big = true)
    }
    val td = s.todo
    if (!s.settings.showEvents && !td.show) return
    Column(
        Modifier.align(Alignment.TopEnd).fillMaxHeight().width(w.vw(46.9f)).testTag(Tags.PANEL).background(Color(0xD1080E13))
            .tap(a::openWeek).padding(start = w.vw(3.8f), end = w.vw(3.8f), top = w.vw(1.9f), bottom = w.vw(3.5f)),
    ) {
        if (td.show) {
            Column(Modifier.padding(top = w.vw(1.6f)).fillMaxWidth().tap(a::openTodo).padding(bottom = w.vw(1.6f))) {
                Line(td.label, w.text(2.5f, WallColors.mint), Modifier.padding(bottom = w.vw(0.4f)))
                td.open.take(3).forEach { TodoLine(it.text, 3.1f) }
            }
            Box(Modifier.fillMaxWidth().height(androidx.compose.ui.unit.Dp(1f)).background(Color(0x40A8D8CC)))
        }
        val maxF = if (td.show) 2 else 3
        var last: String? = null
        var shown = 0
        if (s.settings.showEvents) {
            for (ev in wk.upcoming) {
                if (shown >= maxF) break
                val day = maxOf(ev.start, wk.today)
                val dd = s.clock.dayDiff(day, wk.today)
                val name = if (dd <= 0) "Today" else if (dd == 1) "Tomorrow" else Labels.DAYS[s.clock.weekday(day)]
                Column(Modifier.padding(top = w.vw(2.2f))) {
                    if (name != last) { Line(name, w.text(2.5f, WallColors.mint)); last = name }
                    Line(s.labels.whenText(ev, wk.now), w.text(2.5f, WallColors.bigMuted), Modifier.padding(top = w.vw(0.5f)))
                    FitEventText(ev, s.people, 4.25f, 3f, { v -> w.text(v, lineHeight = 1.12f) }, Modifier.fillMaxWidth())
                }
                shown++
            }
            if (shown == 0) Line("Nothing planned this week", w.text(3f, WallColors.bigMuted), Modifier.padding(top = w.vw(2.2f)))
            Spacer(Modifier.weight(1f))
            Line(
                if (wk.upcoming.size > shown) "+${wk.upcoming.size - shown} more · tap to see the week" else "Tap to see the week",
                w.text(2.05f, WallColors.bigMuted),
            )
        }
    }
}

// ---------- G: rotating spotlight ----------
private data class Spot(val icon: String, val kicker: String, val title: String, val todo: Boolean = false, val weather: Boolean = false, val color: Color = com.madroid.clockwall.ui.theme.Palettes.Dark.mint, val ev: com.madroid.clockwall.model.Event? = null)

private fun spots(s: WallState): List<Spot> {
    val wk = s.week
    val t = wk.days[0].weather
    val cur = wk.current
    val nx = if (s.settings.showEvents) wk.nextEvent() else null
    val cd = s.firstCountdown
    val out = mutableListOf<Spot>()
    if (nx != null) out += Spot("cal", wk.nextKicker(nx, s.labels), nx.title, ev = nx)
    val td = s.todo
    if (td.show) out += Spot(
        "list", td.label + (if (td.open.size > 1) " · tap for all" else ""),
        td.open[0].text + (if (td.open.size > 1) "  +${td.open.size - 1} more" else ""), todo = true,
    )
    if (s.settings.showEvents) {
        for (ad in wk.upcoming) {
            if (ad == nx || !ad.allDay || ad.start >= wk.today + DAY_MS || ad.end <= wk.now) continue
            if (cd != null && cd.title == ad.title && Countdowns.text(cd, wk.today, s.clock) == "Today") continue
            out += Spot("cal", "Today · all day", ad.title, ev = ad)
            break
        }
    }
    if (cd != null) {
        val ct = Countdowns.text(cd, wk.today, s.clock)
        out += Spot("gift", (if (ct == "Today") "Today" else "In $ct") + " · " + Labels.DAYS[s.clock.weekday(cd.start)] + " " + s.clock.parts(cd.start).day, cd.title, ev = cd)
    }
    s.rainShort?.let { r ->
        val pc = Regex("\\((\\d+%)\\)$").find(s.rain ?: "")?.groupValues?.get(1)
        out += Spot("rain", "Rain alert" + (pc?.let { " · $it" } ?: ""), r, color = com.madroid.clockwall.ui.theme.Palettes.Dark.blue)
    }
    if (wk.hasWeather && t != null) {
        val look = Weather.wmo(t.code, null)
        out += Spot(
            cur?.icon ?: look.icon, (cur?.text ?: look.text) + (s.air?.let { " · AQI ${it.aqi} ${it.category.name}" } ?: ""),
            "High ${t.max}° · Low ${t.min}°", weather = true,
        )
    }
    return out
}

@Composable
fun BoxScope.LayoutG(s: WallState, a: WallActions) {
    val w = LocalWall.current
    val t = s.week.days[0].weather
    val cur = s.week.current
    Box(Modifier.align(Alignment.TopStart).padding(start = w.vw(4.4f), top = w.vw(2.6f))) {
        ClockText(s, 21.2f, 3.8f, 0.9f, 0.7f, WallColors.dateOnBig, big = true, tightTime = true)
    }
    if (s.week.hasWeather && (cur != null || t != null)) {
        Row(
            Modifier.align(Alignment.TopEnd).padding(end = w.vw(4.7f), top = w.vw(3.8f)).testTag(Tags.WEATHER).bpn().tap(a::openWeather)
                .padding(horizontal = w.vw(1.8f), vertical = w.vw(0.9f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WallIcon(cur?.icon ?: Weather.wmo(t!!.code, null).icon, w.vw(4f))
            BasicText("${cur?.temp ?: t!!.max}°", Modifier.padding(start = w.vw(1f)), w.text(4.7f, weight = FontWeight.Light, lineHeight = 1f))
        }
    }
    val cards = spots(s)
    if (cards.isEmpty()) return
    var idx by remember { mutableIntStateOf(0) }
    LaunchedEffect(cards.size) {
        while (cards.size > 1) { delay(8_000); idx = (idx + 1) % cards.size }
    }
    val n = idx % cards.size
    val c = cards[n]
    Row(
        Modifier.align(Alignment.BottomStart).padding(start = w.vw(4.4f), end = w.vw(4.4f), bottom = w.vw(3.8f)).fillMaxWidth().height(w.vw(18.3f))
            .testTag(Tags.PANEL).bdk().tap(if (c.todo) a::openTodo else if (c.weather) a::openWeather else a::openWeek)
            .padding(horizontal = w.vw(3.2f), vertical = w.vw(2.5f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val who = c.ev?.let { whoOf(it, s.people) }.orEmpty()
        if (who.isNotEmpty()) {   // someone's event: their initials, large, in their colour
            Box(Modifier.size(w.vw(11f)), contentAlignment = Alignment.Center) { Initials(who, w.vw(if (who.size > 1) 7.5f else 11f)) }
        } else {
            Box(Modifier.size(w.vw(11f)).clip(RoundedCornerShape(w.vw(1.6f))).background(Color(0x29A8D8CC)), contentAlignment = Alignment.Center) {
                WallIcon(c.icon, w.vw(6.7f), c.color)
            }
        }
        Column(Modifier.weight(1f).padding(start = w.vw(2.9f))) {
            if (who.isNotEmpty()) {
                BasicText(
                    androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = who[0].color, fontWeight = FontWeight.Medium))
                        append(whoNames(c.ev!!, s.people) + " · ")
                        pop()
                        append(c.kicker)
                    },
                    style = w.text(3.1f, WallColors.mint), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            } else Line(c.kicker, w.text(3.1f, WallColors.mint))
            FitText(c.title, 6.7f, 4.2f, { v -> w.text(v, lineHeight = 1.1f) }, Modifier.padding(top = w.vw(0.3f)).fillMaxWidth())
        }
        if (cards.size > 1) {
            Row(Modifier.align(Alignment.Top).offset(y = w.vw(-0.3f))) {
                cards.indices.forEach { i ->
                    Box(Modifier.padding(start = w.vw(0.9f)).size(w.vw(1f)).clip(CircleShape).background(if (i == n) WallColors.mint else Color(0x47FFFFFF)))
                }
            }
        }
    }
}

// ---------- H: three big tiles ----------
private data class Tile(val label: String, val big: String, val small: String, val blue: Boolean = false, val weather: Boolean = false, val ev: com.madroid.clockwall.model.Event? = null)

@Composable
fun BoxScope.LayoutH(s: WallState, a: WallActions) {
    val w = LocalWall.current
    val wk = s.week
    Box(Modifier.align(Alignment.TopStart).padding(start = w.vw(4.4f), top = w.vw(2.6f))) {
        ClockText(s, 18.3f, 3.5f, 0.7f, 0.7f, WallColors.dateOnBig, big = true)
    }
    val td = s.todo
    val t = wk.days[0].weather
    val cur = wk.current
    val nx = if (s.settings.showEvents) wk.nextEvent() else null
    val cd = s.firstCountdown
    val tiles = mutableListOf<Tile>()
    val cdSame = nx != null && cd != null && nx.start == cd.start && nx.title == cd.title
    if (nx != null && !cdSame) {
        val nxDay = maxOf(nx.start, wk.today)
        tiles += if (s.clock.dayDiff(nxDay, wk.today) <= 0) {
            Tile("Next up", if (nx.allDay) "All day" else if (nx.start < wk.now) "Now" else s.labels.time(nx.start), nx.title, ev = nx)
        } else {   // a later day: say which day, so it doesn't look like today
            Tile("Next up · " + (if (nx.allDay) "all day" else s.labels.time(nx.start)), s.labels.longDay(nxDay, wk.today), nx.title, ev = nx)
        }
    }
    if (wk.hasWeather && (cur != null || t != null)) {
        val bad = s.airBad
        tiles += Tile(
            "Weather" + (if (cur != null && cur.text.isNotEmpty()) " · " + cur.text.lowercase() else ""),
            "${cur?.temp ?: t!!.max}°",
            s.rainShort ?: (bad?.let { "AQI ${it.aqi} · ${it.category.name}" } ?: (t?.let { "High ${it.max}°  Low ${it.min}°" } ?: "")),
            blue = s.rainShort != null, weather = true,
        )
    }
    if (cd != null) {
        val dd = s.clock.dayDiff(cd.start, wk.today)
        tiles += Tile("Countdown", Countdowns.text(cd, wk.today, s.clock), (if (dd > 1) s.labels.shortDay(cd.start, wk.today) + " · " else "") + cd.title, ev = cd)
    }
    if (s.settings.showEvents && tiles.size < 3) {
        tiles += Tile("This week", "${wk.upcoming.size}", (if (wk.upcoming.size == 1) "event" else "events") + " · tap to see")
    }
    val shown = tiles.take(if (td.show) 2 else 3)
    if (shown.isEmpty() && !td.show) return
    Row(
        Modifier.align(Alignment.BottomStart).padding(start = w.vw(4.4f), end = w.vw(4.4f), bottom = w.vw(3.8f)).fillMaxWidth()
            .height(w.vw(19.2f)).testTag(Tags.PANEL),
    ) {
        if (td.show) {
            Column(Modifier.weight(1.5f).fillMaxHeight().bdk().tap(a::openTodo).padding(horizontal = w.vw(2.2f), vertical = w.vw(1.7f))) {
                Line(td.label + (if (td.open.size > 3) " · tap for all" else ""), w.text(2.2f, WallColors.mint), Modifier.padding(bottom = w.vw(0.6f)))
                td.open.take(3).forEach { TodoLine(it.text, 2.6f) }
            }
        }
        shown.forEachIndexed { i, tl ->
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(start = if (i > 0 || td.show) w.vw(1.75f) else w.vw(0f)).bdk()
                    .tap(if (tl.weather) a::openWeather else a::openWeek).padding(horizontal = w.vw(2.2f), vertical = w.vw(1.9f)),
                verticalArrangement = Arrangement.Center,
            ) {
                Line(tl.label, w.text(2.2f, WallColors.mint))
                FitText(tl.big, 5.7f, 4f, { v -> w.text(v, weight = FontWeight.Light, lineHeight = 1.05f) }, Modifier.padding(top = w.vw(0.4f)).fillMaxWidth())
                val small: (Float) -> androidx.compose.ui.text.TextStyle = { v -> w.text(v, if (tl.blue) w.colors.blue else w.colors.text) }
                if (tl.ev != null) FitEventText(tl.ev.copy(title = tl.small), s.people, 2.8f, 2.1f, small, Modifier.padding(top = w.vw(0.6f)).fillMaxWidth())
                else FitText(tl.small, 2.8f, 2.1f, small, Modifier.padding(top = w.vw(0.6f)).fillMaxWidth())
            }
        }
    }
}
