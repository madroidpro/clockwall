package com.madroid.clockwall.kiosk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import com.madroid.clockwall.ui.common.Button
import com.madroid.clockwall.ui.common.C
import com.madroid.clockwall.ui.common.DesignScreen
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.style
import com.madroid.clockwall.ui.wall.tap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------- the way out ----------

/**
 * The secret way out of kiosk: press and hold the top-left corner for [holdMs]. It watches every
 * touch without taking it, so the wall works as usual, except that the hold itself never counts as a tap.
 */
fun Modifier.cornerHold(enabled: Boolean, corner: Dp = 96.dp, holdMs: Long = 5_000, onHold: () -> Unit): Modifier =
    if (!enabled) this else pointerInput(holdMs) {
        val edge = corner.toPx()
        fun inCorner(p: Offset) = p.x in 0f..edge && p.y in 0f..edge
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!inCorner(down.position)) return@awaitEachGesture
            val letGo = withTimeoutOrNull(holdMs) {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed || !inCorner(c.position) || e.changes.size > 1) break
                }
                true
            }
            if (letGo == null) {
                onHold()
                // Swallow the rest of this touch so the wall doesn't also see a tap.
                do {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    e.changes.forEach { it.consume() }
                } while (e.changes.any { it.pressed })
            }
        }
    }

// ---------- the PIN pad, as in the AndroidKioskPin design ----------

@Composable
private fun Dots(count: Int, filled: Int, compact: Boolean = false) {
    val px = LocalPx.current
    Row(Modifier.padding(top = px.dp(if (compact) 12 else 22), bottom = px.dp(if (compact) 14 else 24)), horizontalArrangement = Arrangement.spacedBy(px.dp(18))) {
        repeat(count) { i ->
            val m = Modifier.size(px.dp(18)).clip(CircleShape)
            Box(if (i < filled) m.background(C.mint) else m.border(2.dp, C.ring, CircleShape))
        }
    }
}

@Composable
private fun Keys(enabled: Boolean, onDigit: (Char) -> Unit, onDelete: () -> Unit, compact: Boolean = false) {
    val px = LocalPx.current
    val rows = listOf("123", "456", "789", " 0<")
    Column(verticalArrangement = Arrangement.spacedBy(px.dp(12))) {
        rows.forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
                r.forEach { k ->
                    val m = Modifier.width(px.dp(96)).height(px.dp(if (compact) 58 else 76))
                    if (k == ' ') Spacer(m)
                    else Box(
                        m.clip(RoundedCornerShape(px.dp(16))).background(Color(0xFF1C2E3A))
                            .semantics { contentDescription = if (k == '<') "Delete" else k.toString() }
                            .tap { if (enabled) { if (k == '<') onDelete() else onDigit(k) } },
                        contentAlignment = Alignment.Center,
                    ) { BasicText(if (k == '<') "⌫" else k.toString(), style = style(30, if (enabled) C.text else C.muted)) }
                }
            }
        }
    }
}

@Composable
private fun Lock(px: com.madroid.clockwall.ui.common.Px) {
    androidx.compose.foundation.Canvas(Modifier.size(px.dp(36))) {
        val u = size.width / 24f
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.7f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawRoundRect(C.mint, Offset(5 * u, 11 * u), androidx.compose.ui.geometry.Size(14 * u, 10 * u),
            androidx.compose.ui.geometry.CornerRadius(2 * u), style = stroke)
        drawArc(C.mint, 180f, 180f, false, Offset(8 * u, 4 * u), androidx.compose.ui.geometry.Size(8 * u, 8 * u), style = stroke)
        drawLine(C.mint, Offset(8 * u, 8 * u), Offset(8 * u, 11 * u), 1.7f * u, androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(C.mint, Offset(16 * u, 8 * u), Offset(16 * u, 11 * u), 1.7f * u, androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

/** The dimmed backdrop and the centred card shared by every kiosk dialog. Taps outside the card do nothing. */
@Composable
internal fun KioskCard(content: @Composable () -> Unit) {
    DesignScreen(Modifier.tap {}, background = Color(0xB8060A0E)) {
        val px = LocalPx.current
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(px.dp(460)).clip(RoundedCornerShape(px.dp(24))).background(C.bg)
                    .padding(start = px.dp(40), end = px.dp(40), top = px.dp(36), bottom = px.dp(32)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Lock(px)
                content()
            }
        }
    }
}

/**
 * Asks for the kiosk PIN. Checks it as soon as the last digit is typed, and keeps the lockout
 * from [PinKeeper] on screen while it runs.
 */
@Composable
fun PinPrompt(keeper: PinKeeper, length: Int, onOk: () -> Unit, onCancel: () -> Unit, title: String = "Enter PIN to leave kiosk") {
    var digits by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var waitUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { keeper.waitRemaining().takeIf { it > 0 }?.let { waitUntil = System.currentTimeMillis() + it } }
    LaunchedEffect(waitUntil) { while (System.currentTimeMillis() < waitUntil) { now = System.currentTimeMillis(); delay(250) }; now = System.currentTimeMillis() }
    val waiting = waitUntil > now
    KioskCard {
        val px = LocalPx.current
        BasicText(title, Modifier.padding(top = px.dp(12)), style(26, weight = FontWeight.Medium))
        Dots(length, digits.length)
        Keys(enabled = !waiting && !busy, onDigit = { d ->
            if (digits.length >= length) return@Keys
            digits += d
            message = null
            if (digits.length == length) {
                busy = true
                val tried = digits
                scope.launch {
                    when (val r = keeper.check(tried)) {
                        PinCheck.Ok -> onOk()
                        is PinCheck.Wrong -> {
                            message = when {
                                r.waitMs > 0 -> "Wrong PIN."
                                r.triesLeft == 1 -> "Wrong PIN. 1 more try before a wait."
                                else -> "Wrong PIN. ${r.triesLeft} more tries before a wait."
                            }
                            if (r.waitMs > 0) waitUntil = System.currentTimeMillis() + r.waitMs
                        }
                        is PinCheck.Wait -> waitUntil = System.currentTimeMillis() + r.waitMs
                    }
                    digits = ""
                    busy = false
                }
            }
        }, onDelete = { digits = digits.dropLast(1) })
        val status = when {
            waiting -> "Try again in ${formatWait(waitUntil - now)}"
            else -> message
        }
        BasicText(status ?: " ", Modifier.padding(top = px.dp(14)), style(17, C.error))
        Box(Modifier.padding(top = px.dp(10))) { Button("Cancel", primary = false, small = true, onClick = onCancel) }
        BasicText("After 5 wrong tries it waits 30 seconds, doubling each time", Modifier.padding(top = px.dp(10)),
            style(14, C.muted).copy(textAlign = TextAlign.Center))
    }
}

internal fun formatWait(ms: Long): String {
    val s = ((ms + 999) / 1000).coerceAtLeast(1)
    return when {
        s < 60 -> "$s s"
        s < 3600 -> "${(s + 59) / 60} min"
        else -> "${s / 3600} h ${(s % 3600 + 59) / 60} min"
    }
}

/** What a correct PIN offers. */
interface KioskExitActions {
    fun pause()
    fun switchToApp()
    fun removeDeviceOwner()
    fun cancel()
}

@Composable
fun KioskExitChoices(actions: KioskExitActions) {
    var confirmRemove by remember { mutableStateOf(false) }
    KioskCard {
        val px = LocalPx.current
        if (!confirmRemove) {
            BasicText("Leave kiosk", Modifier.padding(top = px.dp(12), bottom = px.dp(22)), style(26, weight = FontWeight.Medium))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(px.dp(12))) {
                Wide("Leave kiosk for 10 minutes", "It locks again by itself.", primary = true, onClick = actions::pause)
                Wide("Switch to App mode", "Kiosk stays off until you turn it on again in Settings.", onClick = actions::switchToApp)
                Wide("Remove device owner", "Needed before ClockWall can be uninstalled.", onClick = { confirmRemove = true })
            }
            Box(Modifier.padding(top = px.dp(20))) { Button("Cancel", primary = false, small = true, onClick = actions::cancel) }
        } else {
            BasicText("Remove device owner?", Modifier.padding(top = px.dp(12), bottom = px.dp(14)), style(26, weight = FontWeight.Medium))
            BasicText(
                "ClockWall switches to App mode and can then be uninstalled. To use kiosk again, the tablet has to be factory-reset and the adb command run again.",
                style = style(18, C.navText).copy(textAlign = TextAlign.Center),
            )
            Row(Modifier.padding(top = px.dp(24)), horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
                Button("Keep it", primary = false) { confirmRemove = false }
                Button("Remove", onClick = actions::removeDeviceOwner)
            }
        }
    }
}

@Composable
private fun Wide(title: String, detail: String, primary: Boolean = false, onClick: () -> Unit) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(14))
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (primary) C.mint else Color.Transparent)
            .border(1.dp, if (primary) C.mint else C.ring, shape).tap(onClick)
            .padding(horizontal = px.dp(20), vertical = px.dp(14)),
    ) {
        BasicText(title, style = style(20, if (primary) C.onMint else C.text, FontWeight.Medium))
        BasicText(detail, Modifier.padding(top = px.dp(2)), style(15, if (primary) C.onMint.copy(alpha = 0.75f) else C.muted))
    }
}

// ---------- choosing a PIN ----------

/**
 * Choosing the kiosk PIN: 4 to 8 digits, typed twice. Used in setup (inline) and from Settings (as a dialog).
 */
@Composable
fun PinChooser(onChosen: (String) -> Unit, onCancel: (() -> Unit)?, modifier: Modifier = Modifier, compact: Boolean = false) {
    var first by remember { mutableStateOf<String?>(null) }
    var digits by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val px = LocalPx.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText(if (first == null) "Choose a PIN, 4 to 8 digits" else "Type it again", style = style(24, weight = FontWeight.Medium))
        Dots(maxOf(Pin.MIN, first?.length ?: digits.length.coerceAtLeast(Pin.MIN)).coerceAtMost(Pin.MAX), digits.length, compact)
        Keys(enabled = true, compact = compact, onDigit = { d ->
            if (digits.length < Pin.MAX) { digits += d; message = null }
            val f = first
            if (f != null && digits.length == f.length) {
                if (digits == f) onChosen(f) else { message = "Those didn't match. Choose the PIN again."; first = null }
                digits = ""
            }
        }, onDelete = { digits = digits.dropLast(1) })
        BasicText(message ?: " ", Modifier.padding(top = px.dp(if (compact) 6 else 12)), style(16, C.error))
        Row(Modifier.padding(top = px.dp(if (compact) 4 else 8)), horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
            if (onCancel != null) Button("Cancel", primary = false, small = true, onClick = onCancel)
            if (first == null) Button("OK", small = true, enabled = Pin.isValid(digits)) { first = digits; digits = "" }
            else Button("Start over", primary = false, small = true) { first = null; digits = "" }
        }
    }
}

/** [PinChooser] in a kiosk card, for Settings. */
@Composable
fun PinChooserDialog(onChosen: (String) -> Unit, onCancel: () -> Unit) {
    KioskCard {
        val px = LocalPx.current
        PinChooser(onChosen, onCancel, Modifier.padding(top = px.dp(12)))
        BasicText(
            "If you forget it, the only way out of kiosk is adb or a factory reset.",
            Modifier.padding(top = px.dp(12)), style(14, C.muted).copy(textAlign = TextAlign.Center),
        )
    }
}

