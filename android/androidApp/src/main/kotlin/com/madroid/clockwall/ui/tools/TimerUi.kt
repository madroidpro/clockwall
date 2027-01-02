package com.madroid.clockwall.ui.tools

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import com.madroid.clockwall.ui.common.C
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.tools.Countdown
import com.madroid.clockwall.tools.TimerActions
import com.madroid.clockwall.tools.TimerState
import com.madroid.clockwall.ui.theme.LocalWall
import com.madroid.clockwall.ui.theme.Wall
import com.madroid.clockwall.ui.theme.WallColors
import com.madroid.clockwall.ui.theme.text
import com.madroid.clockwall.ui.wall.Line
import com.madroid.clockwall.ui.wall.tap
import kotlinx.coroutines.delay

/**
 * The kitchen timer as the wall sees it. [elapsed] is the timer's clock (time since boot); [wallNow] is the
 * ordinary clock, used only to say when it ends. Both are passed in so tests can fix them.
 */
class TimerUi(
    val state: TimerState,
    val lastCustomMs: Long,
    val actions: TimerActions,
    val elapsed: () -> Long,
    val wallNow: () -> Long = System::currentTimeMillis,
)

object TimerTags {
    const val CHIP = "timer-chip"
}

private val Amber: Color @Composable @ReadOnlyComposable get() = C.x.amber
private val Dim: Color @Composable @ReadOnlyComposable get() = C.x.dim
private val Card: Color @Composable @ReadOnlyComposable get() = C.x.bg
private val Key: Color @Composable @ReadOnlyComposable get() = C.x.key
private val ChipBg = Color(0xDB0B141B)   // the wall's timer chip (always dark)
private val Track: Color @Composable @ReadOnlyComposable get() = C.x.track

/** The last 10 seconds are shown in amber. */
private const val LAST_SECONDS = 10_000L

/** The timer's clock, read four times a second while something is counting. */
@Composable
fun rememberNow(clock: () -> Long, running: Boolean): Long {
    var now by remember { mutableLongStateOf(clock()) }
    LaunchedEffect(running, clock) {
        now = clock()
        while (running) {
            delay(250)
            now = clock()
        }
    }
    return now
}

/**
 * Where the running timer sits on each layout, as fractions of the screen (left, top). Each spot is clear of
 * the clock, date, weather and panels, and of the sun and moon's path (see SunPathTest), except in H, whose
 * free sky is where the sun travels: there it sits top right and the sun passes behind it.
 */
fun timerSpot(layout: Layout): Pair<Float, Float> = when (layout) {
    Layout.A, Layout.B -> 0.705f to 0.615f
    Layout.C -> 0.40f to 0.42f
    Layout.D -> 0.796f to 0.80f
    Layout.E -> 0.365f to 0.075f
    Layout.F -> 0.047f to 0.33f
    Layout.G -> 0.57f to 0.047f
    Layout.H -> 0.796f to 0.047f
}

// ---------- Drawing ----------

private fun DrawScope.ring(fraction: Float, color: Color, width: Float, track: Color) {
    val inset = width / 2
    val arcSize = Size(size.width - width, size.height - width)
    drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(width))
    if (fraction > 0f) drawArc(color, -90f, 360f * fraction, false, Offset(inset, inset), arcSize, style = Stroke(width, cap = StrokeCap.Round))
}

/** A stopwatch outline, as in the design. */
private fun DrawScope.stopwatch(color: Color) {
    val u = size.width / 24f
    val s = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawCircle(color, 7.5f * u, Offset(12f * u, 13.5f * u), style = s)
    drawLine(color, Offset(12f * u, 13.5f * u), Offset(12f * u, 9.5f * u), s.width, StrokeCap.Round)
    drawLine(color, Offset(9.5f * u, 2.5f * u), Offset(14.5f * u, 2.5f * u), s.width, StrokeCap.Round)
    drawLine(color, Offset(18.5f * u, 6.5f * u), Offset(20f * u, 5f * u), s.width, StrokeCap.Round)
}

private fun DrawScope.bell(color: Color) {
    val u = size.width / 24f
    val s = Stroke(1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val body = Path().apply {
        moveTo(6f * u, 16f * u); lineTo(6f * u, 11f * u)
        cubicTo(6f * u, 7.7f * u, 8.7f * u, 5f * u, 12f * u, 5f * u)
        cubicTo(15.3f * u, 5f * u, 18f * u, 7.7f * u, 18f * u, 11f * u)
        lineTo(18f * u, 16f * u); lineTo(19.5f * u, 18f * u); lineTo(4.5f * u, 18f * u); close()
    }
    drawPath(body, color, style = s)
    val clapper = Path().apply { moveTo(10f * u, 20.5f * u); cubicTo(10f * u, 21.6f * u, 11f * u, 22.5f * u, 12f * u, 22.5f * u); cubicTo(13f * u, 22.5f * u, 14f * u, 21.6f * u, 14f * u, 20.5f * u) }
    drawPath(clapper, color, style = s)
    drawLine(color, Offset(12f * u, 3f * u), Offset(12f * u, 5f * u), s.width, StrokeCap.Round)
}

@Composable
private fun Icon(size: Dp, modifier: Modifier = Modifier, draw: DrawScope.() -> Unit) = Canvas(modifier.size(size)) { draw() }

private val tabular = TextStyle(fontFeatureSettings = "tnum")

private fun Wall.digits(sizeVw: Float, color: Color = colors.text) = text(sizeVw, color, FontWeight.Light, lineHeight = 1.05f).merge(tabular)

// ---------- Tap-bar button ----------

@Composable
fun TimerButton(onClick: () -> Unit) {
    val w = LocalWall.current
    Row(
        Modifier.clip(RoundedCornerShape(w.vw(0.6f))).background(Color(0xE62A3D4B)).tap(onClick)
            .padding(horizontal = w.vw(1.4f), vertical = w.vw(0.8f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(w.vw(1.6f)) { stopwatch(w.colors.mint) }
        Spacer(Modifier.width(w.vw(0.7f)))
        Line("Timer", w.text(1.3f, weight = FontWeight.Medium))
    }
}

// ---------- The chip on the wall ----------

@Composable
fun TimerChip(ui: TimerUi, c: Countdown, labelTime: (Long) -> String, night: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val w = LocalWall.current
    val now = rememberNow(ui.elapsed, !c.paused)
    val left = c.left(now)
    val last = !c.paused && left <= LAST_SECONDS
    val color = if (last) Amber else WallColors.mint
    val fraction by animateFloatAsState(c.fraction(now), tween(260, easing = LinearEasing), label = "ring")
    val pulse = rememberInfiniteTransition(label = "pulse")
    val breathe by pulse.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "breathe")
    Row(
        modifier.testTag(TimerTags.CHIP).alpha(if (night) 0.8f else 1f).width(w.vw(18f)).height(w.vw(7.8f))
            .clip(RoundedCornerShape(w.vw(1.4f))).background(ChipBg).tap(onOpen).padding(horizontal = w.vw(1.3f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(w.vw(5.6f)), contentAlignment = Alignment.Center) {
            val track = Track
            Canvas(Modifier.fillMaxSize()) { ring(fraction, color, w.px(0.5f), track) }
            Icon(w.vw(1.9f), Modifier.alpha(if (c.paused) 0.55f else breathe)) { stopwatch(color) }
        }
        Spacer(Modifier.width(w.vw(1.1f)))
        Column {
            Line(Countdown.clock(left), w.digits(3.1f, if (last) Amber else WallColors.text), Modifier.alpha(if (c.paused) breathe else 1f))
            Line(
                if (c.paused) "Paused" else "ends ${labelTime(ui.wallNow() + left)}",
                w.text(1.0f, WallColors.muted), Modifier.padding(top = w.vw(0.35f)),
            )
        }
    }
}

// ---------- Shared pieces for the timer screens ----------

/** A dimmed layer over everything: taps on it close the screen, and 30 seconds without a touch close it too. */
@Composable
private fun Scrim(onClose: (() -> Unit)?, idleClose: Boolean = true, content: @Composable () -> Unit) {
    var touched by remember { mutableIntStateOf(0) }
    if (idleClose && onClose != null) LaunchedEffect(touched) { delay(30_000); onClose() }
    Box(
        Modifier.fillMaxSize().background(Dim)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); touched++ } } }
            .tap { onClose?.invoke() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Btn(label: String, primary: Boolean, width: Dp, big: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val w = LocalWall.current
    Box(
        Modifier.width(width).clip(RoundedCornerShape(w.vw(0.95f)))
            .then(if (primary) Modifier.background(if (enabled) WallColors.mint else WallColors.button) else Modifier.background(Card).border(w.vw(0.08f), WallColors.border, RoundedCornerShape(w.vw(0.95f))))
            .tap { if (enabled) onClick() }
            .padding(vertical = w.vw(if (big) 1.4f else 1.1f)),
        contentAlignment = Alignment.Center,
    ) {
        Line(label, w.text(if (big) 1.9f else 1.6f, if (primary && enabled) WallColors.darkMint else WallColors.text, FontWeight.Medium).copy(textAlign = TextAlign.Center))
    }
}

// ---------- Picker ----------

@Composable
fun TimerPicker(lastCustomMs: Long, onPreset: (Long) -> Unit, onCustom: (Long) -> Unit, onClose: () -> Unit) {
    val w = LocalWall.current
    var minutes by remember { mutableIntStateOf((lastCustomMs / 60_000).toInt().coerceIn(0, 99)) }
    var seconds by remember { mutableIntStateOf((lastCustomMs / 1000 % 60).toInt() / 5 * 5) }
    val custom = minutes * 60_000L + seconds * 1000L
    Scrim(onClose) {
        Column(Modifier.width(w.vw(78f)).clip(RoundedCornerShape(w.vw(1.9f))).background(Card).tap {}.padding(horizontal = w.vw(3.4f), vertical = w.vw(2.8f))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(w.vw(2.3f)) { stopwatch(w.colors.mint) }
                Spacer(Modifier.width(w.vw(0.9f)))
                Line("Timer", w.text(2.2f, weight = FontWeight.Medium), Modifier.weight(1f))
                Box(Modifier.size(w.vw(3.8f)).clip(CircleShape).background(Key).tap(onClose), contentAlignment = Alignment.Center) {
                    Line("×", w.text(2.0f))
                }
            }
            Row(Modifier.padding(top = w.vw(2.2f))) {
                Column(Modifier.width(w.vw(38.3f))) {
                    Line("Quick start: tap to begin", w.text(1.25f, WallColors.muted), Modifier.padding(bottom = w.vw(1.1f)))
                    Countdown.PRESET_MINUTES.chunked(3).forEach { row ->
                        Row(Modifier.padding(bottom = w.vw(1.25f)), horizontalArrangement = Arrangement.spacedBy(w.vw(1.25f))) {
                            row.forEach { m ->
                                Column(
                                    Modifier.width(w.vw(11.7f)).height(w.vw(8.1f)).clip(RoundedCornerShape(w.vw(1.4f))).background(Key)
                                        .tap { onPreset(m * 60_000L) },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                                ) {
                                    Line("$m", w.digits(3.1f))
                                    Line("min", w.text(1.25f, WallColors.muted), Modifier.padding(top = w.vw(0.3f)))
                                }
                            }
                        }
                    }
                }
                Box(Modifier.padding(horizontal = w.vw(3.4f)).width(w.vw(0.08f)).height(w.vw(27f)).background(WallColors.line))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Line("Or set your own", w.text(1.25f, WallColors.muted), Modifier.fillMaxWidth().padding(bottom = w.vw(1.1f)))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Stepper(minutes, "min", onMore = { minutes = (minutes + 1).coerceAtMost(99) }, onLess = { minutes = (minutes - 1).coerceAtLeast(0) })
                        Line(":", w.digits(4.2f), Modifier.padding(horizontal = w.vw(1.6f)))
                        Stepper(seconds, "sec", onMore = { seconds = (seconds + 5) % 60 }, onLess = { seconds = (seconds + 55) % 60 })
                    }
                    Spacer(Modifier.height(w.vw(1.7f)))
                    Btn("Start ${Countdown.clock(custom)}", primary = true, width = w.vw(26f), enabled = custom > 0) { onCustom(custom) }
                }
            }
        }
    }
}

@Composable
private fun Stepper(value: Int, unit: String, onMore: () -> Unit, onLess: () -> Unit) {
    val w = LocalWall.current
    @Composable fun Round(label: String, desc: String, onClick: () -> Unit) = Box(
        Modifier.size(w.vw(5f)).clip(CircleShape).border(w.vw(0.08f), WallColors.border, CircleShape).tap(onClick)
            .then(Modifier.testTag("$unit-$desc")),
        contentAlignment = Alignment.Center,
    ) { Line(label, w.text(2.3f, weight = FontWeight.Light)) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Round("+", "more", onMore)
        Line(value.toString().padStart(2, '0'), w.digits(5f), Modifier.padding(top = w.vw(0.8f)))
        Line(unit, w.text(1.2f, WallColors.muted), Modifier.padding(bottom = w.vw(0.8f)))
        Round("−", "less", onLess)
    }
}

// ---------- Full view ----------

@Composable
fun TimerFull(ui: TimerUi, c: Countdown, labelTime: (Long) -> String, onClose: () -> Unit) {
    val w = LocalWall.current
    val now = rememberNow(ui.elapsed, !c.paused)
    val left = c.left(now)
    val last = !c.paused && left <= LAST_SECONDS
    val color = if (last) Amber else WallColors.mint
    val fraction by animateFloatAsState(c.fraction(now), tween(260, easing = LinearEasing), label = "ring")
    val blink = rememberInfiniteTransition(label = "blink")
    val slow by blink.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "slow")
    Scrim(onClose) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(w.vw(33.6f)).tap {}, contentAlignment = Alignment.Center) {
                val track = Track
                Canvas(Modifier.fillMaxSize()) { ring(fraction, color, w.px(1.25f), track) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Line("${Countdown.describe(c.totalMs)} timer", w.text(1.55f, WallColors.muted))
                    Line(Countdown.clock(left), w.digits(9.4f, if (last) Amber else WallColors.text), Modifier.alpha(if (c.paused) slow else 1f))
                    Line(if (c.paused) "Paused" else "Ends at ${labelTime(ui.wallNow() + left)}", w.text(1.55f, if (c.paused) WallColors.muted else WallColors.mint))
                }
            }
            Row(Modifier.padding(top = w.vw(3.4f)).tap {}, horizontalArrangement = Arrangement.spacedBy(w.vw(1.25f))) {
                Btn("+1 min", primary = false, width = w.vw(13.3f)) { ui.actions.plusMinute() }
                if (c.paused) Btn("Resume", primary = true, width = w.vw(13.3f)) { ui.actions.resume() }
                else Btn("Pause", primary = true, width = w.vw(13.3f)) { ui.actions.pause() }
                Btn("Cancel", primary = false, width = w.vw(13.3f)) { ui.actions.cancel(); onClose() }
            }
            Line("Tap outside to go back to the wall. The timer keeps running.", w.text(1.25f, WallColors.muted), Modifier.padding(top = w.vw(1.6f)))
        }
    }
}

// ---------- Time's up ----------

@Composable
fun TimerDone(ui: TimerUi, up: TimerState.Up, labelTime: (Long) -> String) {
    val w = LocalWall.current
    val amber = Amber
    val now = rememberNow(ui.elapsed, true)
    val chiming = up.chiming(now)
    val anim = rememberInfiniteTransition(label = "done")
    val ripple by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing)), label = "ripple")
    val glow by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "glow")
    val swing by anim.animateFloat(0f, 0f, infiniteRepeatable(keyframes {
        durationMillis = 2000
        0f at 0; 14f at 300; -12f at 600; 8f at 900; -5f at 1200; 0f at 1500; 0f at 2000
    }), label = "swing")
    // A tap anywhere dismisses it, as the note says; the buttons do their own thing first.
    Scrim(onClose = { ui.actions.dismiss() }, idleClose = false) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cx = maxWidth / 2
            val cy = maxHeight * 0.41f
            val circle = w.vw(23.4f)
            if (chiming) {
                for (k in 0 until 3) {
                    val t = (ripple + k / 3f) % 1f
                    Box(
                        Modifier.offset(cx - w.vw(20.3f), cy - w.vw(20.3f)).size(w.vw(40.6f))
                            .scale(0.35f + 1.25f * t).alpha(0.75f * (1f - t))
                            .border(w.vw(0.25f), Amber, CircleShape),
                    )
                }
            }
            Box(
                Modifier.offset(cx - circle / 2, cy - circle / 2).size(circle)
                    .drawBehind { if (chiming) drawCircle(amber.copy(alpha = 0.22f * glow), radius = size.width / 2 + w.px(3.5f) * glow) }
                    .clip(CircleShape).background(C.x.keyAlt),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.size(w.vw(7.5f))) { rotate(if (chiming) swing else 0f, Offset(size.width / 2, size.height * 0.08f)) { bell(amber) } }
                    Line("Time's up", w.text(3.1f, weight = FontWeight.Medium), Modifier.padding(top = w.vw(0.8f)))
                    Line("${Countdown.describe(up.totalMs)} timer", w.text(1.4f, WallColors.muted), Modifier.padding(top = w.vw(0.3f)))
                }
            }
            Column(Modifier.fillMaxWidth().offset(y = maxHeight * 0.675f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(w.vw(1.25f)), verticalAlignment = Alignment.CenterVertically) {
                    Btn("+1 min", primary = false, width = w.vw(15.6f)) { ui.actions.plusMinute() }
                    Btn("Dismiss", primary = true, width = w.vw(18.8f), big = true) { ui.actions.dismiss() }
                }
                val wentOff = ui.wallNow() - (now - up.since)
                Line(
                    if (chiming) "Chiming · stops by itself after 1 minute. A tap anywhere also dismisses."
                    else "Went off at ${labelTime(wentOff)}. Tap anywhere to dismiss.",
                    w.text(1.25f, WallColors.muted), Modifier.padding(top = w.vw(1.6f)),
                )
            }
        }
    }
}
