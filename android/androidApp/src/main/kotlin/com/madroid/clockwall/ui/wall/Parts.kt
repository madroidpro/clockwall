package com.madroid.clockwall.ui.wall

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.madroid.clockwall.events.Countdown
import com.madroid.clockwall.sky.Rgb
import com.madroid.clockwall.system.BatteryState
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.theme.LocalWall
import com.madroid.clockwall.ui.theme.Wall
import com.madroid.clockwall.ui.theme.WallColors
import com.madroid.clockwall.ui.theme.WallIcon
import com.madroid.clockwall.ui.theme.clockShadow
import com.madroid.clockwall.ui.theme.text
import com.madroid.clockwall.weather.Weather

/** Test tags for the parts the sun and moon must stay clear of. */
object Tags {
    const val TIME = "time"
    const val DATE = "date"
    const val WEATHER = "weather"
    const val PANEL = "panel"
    const val WALL = "wall"
}

/** What a tap on the wall opens. */
interface WallActions {
    fun openWeek()
    fun openTodo()
    fun openWeather()
    fun openMeals() {}
}

fun Rgb.toColor(): Color = Color(r, g, b)
fun hex(s: String): Color = Rgb.of(s).toColor()

/** A single line of text, cut off with "…" when it doesn't fit. */
@Composable
fun Line(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1) =
    BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = maxLines, softWrap = maxLines > 1)

/** Tapping without the ripple: the wall isn't a button board. */
@Composable
fun Modifier.tap(onClick: () -> Unit): Modifier =
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)

/**
 * Text that gets smaller, down to [minVw], before it's cut off with "…", as `fitLater` in the web version.
 */
@Composable
fun FitText(text: String, maxVw: Float, minVw: Float, style: (Float) -> TextStyle, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val wall = LocalWall.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val widthPx = with(density) { maxWidth.toPx() }
        val size = remember(text, maxVw, minVw, widthPx, wall.widthDp) {
            var v = maxVw
            while (v > minVw) {
                val w = measurer.measure(text, style(v), maxLines = 1, softWrap = false).size.width
                if (w <= widthPx + 1) break
                v = maxOf(minVw, Math.round((v - 0.2f) * 10) / 10f)
            }
            v
        }
        Line(text, style(size))
    }
}

/** The clock and date. */
@Composable
fun ClockText(
    s: WallState,
    timeVw: Float,
    dateVw: Float,
    dateTop: Float,
    dateStart: Float,
    dateColor: Color = WallColors.mint,
    big: Boolean = false,
    tightTime: Boolean = false,
    shadow: Boolean = true,
    besideTime: (@Composable () -> Unit)? = null,
) {
    val w = LocalWall.current
    val sh = if (shadow) clockShadow(big) else null
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            BasicText(
                s.labels.clockFace(s.now),
                Modifier.testTag(Tags.TIME),
                w.text(timeVw, weight = FontWeight.Light, lineHeight = 1f, shadow = sh)
                    .copy(letterSpacing = if (tightTime) (-0.03).em else (-0.02).em),
                maxLines = 1, softWrap = false,
            )
            if (besideTime != null) Box(Modifier.padding(start = w.vw(2f), bottom = w.vw(1.4f))) { besideTime() }
        }
        val dateShadow = if (big) androidx.compose.ui.graphics.Shadow(Color(0x99000000), androidx.compose.ui.geometry.Offset(0f, 2f), 10f) else sh
        BasicText(
            s.labels.dateLine(s.now),
            Modifier.padding(top = w.vw(dateTop), start = w.vw(dateStart)).testTag(Tags.DATE),
            w.text(dateVw, dateColor, shadow = dateShadow), maxLines = 1, softWrap = false,
        )
    }
}

/** AQI with its colour dot, and the rain alert: the line under the weather in A, B, C and D. */
@Composable
fun Extras(s: WallState, modifier: Modifier = Modifier) {
    val w = LocalWall.current
    if (s.air == null && s.rain == null) return
    FlowRow(modifier, verticalArrangement = Arrangement.Center) {
        s.air?.let { aq ->
            Row(Modifier.padding(end = w.vw(1.1f)), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(w.vw(0.8f)).clip(CircleShape).background(hex(aq.category.color)))
                Spacer(Modifier.width(w.vw(0.5f)))
                Line("AQI ${aq.aqi} · ${aq.category.name}", w.text(1.05f))
            }
        }
        s.rain?.let { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                WallIcon("rain", w.vw(1.4f), WallColors.rain)
                Spacer(Modifier.width(w.vw(0.4f)))
                Line(r, w.text(1.05f, WallColors.rain))
            }
        }
    }
}

/** The current weather card of layouts A and B. */
@Composable
fun WeatherCard(s: WallState, actions: WallActions, modifier: Modifier = Modifier) {
    val w = LocalWall.current
    val t = s.week.days[0].weather
    val cur = s.week.current
    Column(
        modifier.testTag(Tags.WEATHER).background(WallColors.panel(s.night)).tap(actions::openWeather)
            .padding(horizontal = w.vw(1.6f), vertical = w.vw(1.2f)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val iconName = cur?.icon ?: t?.let { Weather.wmo(it.code, null).icon }
            if (iconName != null) { WallIcon(iconName, w.vw(3.4f)); Spacer(Modifier.width(w.vw(1.2f))) }
            if (cur != null) {
                BasicText("${cur.temp}°", Modifier.padding(end = w.vw(1.2f)), w.text(4.1f, weight = FontWeight.Light, lineHeight = 1f))
            }
            Column {
                Line(cur?.text ?: t?.let { Weather.wmo(it.code, null).text } ?: "", w.text(1.5f))
                if (t != null) Line("High ${t.max}°  Low ${t.min}°", w.text(1.2f, WallColors.mint))
            }
        }
        Extras(s, Modifier.padding(top = w.vw(0.8f)))
    }
}

/** Countdown chips under the date. */
@Composable
fun CountdownChips(s: WallState, modifier: Modifier = Modifier, fill: Boolean = false) {
    val w = LocalWall.current
    if (s.countdowns.isEmpty()) return
    Row(modifier) {
        s.countdowns.forEach { c -> Chip(c, w, if (fill) Modifier.weight(1f) else Modifier.widthIn(max = w.vw(24f)), s.people) }
    }
}

@Composable
private fun Chip(c: Countdown, w: Wall, modifier: Modifier, people: List<com.madroid.clockwall.ui.PersonUi>) {
    Row(
        modifier.padding(end = w.vw(0.9f)).clip(RoundedCornerShape(w.vw(0.8f))).background(Color(0x9E0A1218))
            .padding(start = w.vw(0.9f), end = w.vw(1.3f), top = w.vw(0.7f), bottom = w.vw(0.7f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.widthIn(min = w.vw(3.4f)).padding(end = w.vw(1f)), horizontalAlignment = Alignment.CenterHorizontally) {
            if (c.unit == null) BasicText(c.big, style = w.text(1.7f, weight = FontWeight.Light, lineHeight = 1f))
            else {
                BasicText(c.big, style = w.text(2.7f, weight = FontWeight.Light, lineHeight = 1f))
                BasicText(c.unit!!, Modifier.padding(top = w.vw(0.2f)), w.text(0.9f, WallColors.mint, lineHeight = 1f))
            }
        }
        Column {
            EventLine(c.event, people, w.text(1.35f))
            Line(c.whenText, w.text(0.95f, WallColors.muted), Modifier.padding(top = w.vw(0.15f)))
        }
    }
}

/** The badge's colour says how much charge is left: green above 75%, yellow above 20%, red at 20% or less. */
fun batteryColor(percent: Int, p: com.madroid.clockwall.ui.theme.Palette = com.madroid.clockwall.ui.theme.Palettes.Dark): Color = when {
    percent > 75 -> p.batteryHigh
    percent > 20 -> p.batteryMid
    else -> p.batteryLow
}

/** The battery badge: top right, or top centre on the big layouts (shown there only when unplugged). */
@Composable
fun BatteryBadge(b: BatteryState, modifier: Modifier = Modifier) {
    val w = LocalWall.current
    val color = batteryColor(b.percent)
    Row(
        modifier.clip(RoundedCornerShape(w.vw(0.6f))).background(Color(0x990A1218))
            .padding(horizontal = w.vw(0.8f), vertical = w.vw(0.45f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(w.vw(2.1f)).height(w.vw(1f)).border(w.vw(0.12f), color, RoundedCornerShape(w.vw(0.2f)))
                .padding(w.vw(0.22f)),
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(maxOf(b.percent, 6) / 100f).background(color, RoundedCornerShape(w.vw(0.08f))))
        }
        Box(Modifier.padding(end = w.vw(0.6f)).width(w.vw(0.18f)).height(w.vw(0.45f)).background(color, RoundedCornerShape(topEnd = w.vw(0.1f), bottomEnd = w.vw(0.1f))))
        Line("${b.percent}%", w.text(1.05f, color))
        Line(b.stateText, w.text(1.05f, color.copy(alpha = 0.85f)), Modifier.padding(start = w.vw(0.6f)))
    }
}

/** One open to-do item with an empty ring, for the small to-do cards. [sizeVw] is the text size. */
@Composable
fun TodoLine(text: String, sizeVw: Float, color: Color = WallColors.text) {
    val w = LocalWall.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(w.vw(sizeVw * 0.8f)).border(w.vw(0.16f), WallColors.mint, CircleShape))
        Spacer(Modifier.width(w.vw(sizeVw * 0.6f)))
        Line(text, w.text(sizeVw, color, lineHeight = 1.3f))
    }
}

/** A panel with the web version's dark glass background (the wall is always dark). */
fun Modifier.panel(night: Boolean, radius: Dp = 0.dp): Modifier {
    val c = com.madroid.clockwall.ui.theme.Palettes.Dark.let { if (night) it.panelNight else it.panel }
    return if (radius == 0.dp) background(c) else clip(RoundedCornerShape(radius)).background(c)
}
