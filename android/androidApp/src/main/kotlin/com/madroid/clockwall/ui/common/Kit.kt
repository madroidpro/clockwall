package com.madroid.clockwall.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.data.DisplayMode
import com.madroid.clockwall.data.SceneMode
import com.madroid.clockwall.data.SettingsStore
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.model.CountdownMode
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.repo.Endpoints
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.scenes.Scenes
import com.madroid.clockwall.ui.theme.Inter
import com.madroid.clockwall.ui.wall.tap


// Colours and sizes from the Android screens in docs/designs (drawn at 1280×800).
internal object C {
    private val p: com.madroid.clockwall.ui.theme.Palette @Composable @ReadOnlyComposable get() = com.madroid.clockwall.ui.theme.LocalWall.current.colors
    val bg: Color @Composable @ReadOnlyComposable get() = p.bg
    val nav: Color @Composable @ReadOnlyComposable get() = p.nav
    val navOn: Color @Composable @ReadOnlyComposable get() = p.navOn
    val text: Color @Composable @ReadOnlyComposable get() = p.pageText
    val navText: Color @Composable @ReadOnlyComposable get() = p.navText
    val muted: Color @Composable @ReadOnlyComposable get() = p.pageMuted
    val mint: Color @Composable @ReadOnlyComposable get() = p.accent
    val onMint: Color @Composable @ReadOnlyComposable get() = p.onAccent
    val line: Color @Composable @ReadOnlyComposable get() = p.pageLine
    val ring: Color @Composable @ReadOnlyComposable get() = p.ring
    val error: Color @Composable @ReadOnlyComposable get() = p.error
    /** The rest of the palette, for the pages' own tiles and washes. */
    val x: com.madroid.clockwall.ui.theme.Palette @Composable @ReadOnlyComposable get() = p
}

/** Design pixels at 1280 wide, scaled to this screen. */
internal class Px(val k: Float, val density: androidx.compose.ui.unit.Density) {
    fun dp(v: Int): Dp = (v * k).dp
    fun sp(v: Int): TextUnit = with(density) { (v * k).dp.toSp() }
}

internal val LocalPx = staticCompositionLocalOf<Px> { error("no Px") }

@Composable
internal fun style(size: Int, color: Color = C.text, weight: FontWeight = FontWeight.Normal, mono: Boolean = false): TextStyle {
    val px = LocalPx.current
    return TextStyle(fontFamily = if (mono) FontFamily.Monospace else Inter, fontSize = px.sp(size), color = color, fontWeight = weight, lineHeight = px.sp((size * 1.4f).toInt()))
}


@Composable
internal fun Button(label: String, primary: Boolean = true, small: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(12))
    val base = Modifier.clip(shape).alpha(if (enabled) 1f else 0.5f)
    val m = if (primary) base.background(C.mint) else base.border(1.dp, C.ring, shape)
    BasicText(
        label,
        m.tap { if (enabled) onClick() }.padding(horizontal = px.dp(if (small) 16 else 28), vertical = px.dp(if (small) 8 else 14)),
        style(if (small) 18 else 20, if (primary) C.onMint else C.text, if (primary) FontWeight.Medium else FontWeight.Normal),
    )
}

@Composable
internal fun Radio(on: Boolean) {
    val px = LocalPx.current
    Box(Modifier.size(px.dp(26)).border(2.dp, if (on) C.mint else C.ring, CircleShape), contentAlignment = Alignment.Center) {
        if (on) Box(Modifier.size(px.dp(12)).clip(CircleShape).background(C.mint))
    }
}

/** A choice with a radio ring, a title and an explanation, as the display-mode rows in the design. */
@Composable
internal fun ChoiceRow(title: String, detail: String?, on: Boolean, enabled: Boolean = true, onClick: () -> Unit, extra: @Composable ColumnScope.() -> Unit = {}) {
    val px = LocalPx.current
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.65f).tap { if (enabled) onClick() }.padding(vertical = px.dp(18)),
        verticalAlignment = Alignment.Top,
    ) {
        Radio(on)
        Column(Modifier.weight(1f).padding(start = px.dp(18))) {
            BasicText(title, style = style(22))
            if (detail != null) BasicText(detail, Modifier.padding(top = px.dp(4)), style(17, C.muted))
            extra()
        }
    }
    Divider()
}

@Composable
internal fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))

@Composable
internal fun Switch(on: Boolean) {
    val px = LocalPx.current
    Box(
        Modifier.width(px.dp(52)).height(px.dp(30)).clip(RoundedCornerShape(50)).background(if (on) C.mint else C.ring).padding(px.dp(3)),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(px.dp(24)).clip(CircleShape).background(if (on) C.onMint else C.navText)) }
}

@Composable
internal fun ToggleRow(title: String, detail: String? = null, on: Boolean, onChange: (Boolean) -> Unit) {
    val px = LocalPx.current
    Row(Modifier.fillMaxWidth().tap { onChange(!on) }.padding(vertical = px.dp(18)), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(title, style = style(22))
            if (detail != null) BasicText(detail, Modifier.padding(top = px.dp(4)), style(17, C.muted))
        }
        Switch(on)
    }
    Divider()
}

/** A row with a value and − / + buttons, for hours and intervals. */
@Composable
internal fun StepRow(title: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val px = LocalPx.current
    Row(Modifier.fillMaxWidth().padding(vertical = px.dp(14)), verticalAlignment = Alignment.CenterVertically) {
        BasicText(title, Modifier.weight(1f), style(22))
        Button("−", primary = false, small = true, onClick = onMinus)
        BasicText(value, Modifier.width(px.dp(150)), style(20).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center))
        Button("+", primary = false, small = true, onClick = onPlus)
    }
    Divider()
}

@Composable
internal fun Note(text: String, mono: String? = null) {
    val px = LocalPx.current
    Column(Modifier.padding(top = px.dp(12)).fillMaxWidth().clip(RoundedCornerShape(px.dp(12))).background(C.nav).padding(horizontal = px.dp(16), vertical = px.dp(14))) {
        BasicText(text, style = style(16, C.navText))
        if (mono != null) BasicText(mono, Modifier.padding(top = px.dp(4)), style(15, C.mint, mono = true))
    }
}

@Composable
internal fun Field(state: TextFieldState, hint: String, secret: Boolean = false, keyboard: KeyboardType = KeyboardType.Text) {
    val px = LocalPx.current
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(px.dp(12))).border(1.dp, C.ring, RoundedCornerShape(px.dp(12))).padding(horizontal = px.dp(16), vertical = px.dp(14))) {
        if (state.text.isEmpty()) BasicText(hint, style = style(18, C.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val options = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false)
        if (secret) {
            BasicSecureTextField(state, Modifier.fillMaxWidth(), textStyle = style(18), cursorBrush = SolidColor(C.mint), keyboardOptions = options)
        } else {
            BasicTextField(state, Modifier.fillMaxWidth(), textStyle = style(18), lineLimits = TextFieldLineLimits.SingleLine, cursorBrush = SolidColor(C.mint), keyboardOptions = options)
        }
    }
}

@Composable
internal fun Status(text: String) {
    val px = LocalPx.current
    BasicText(text, Modifier.padding(vertical = px.dp(12)), style(17, C.muted))
}


/** Provides design-pixel scaling for a screen drawn at 1280 wide. */
@Composable
internal fun DesignScreen(modifier: Modifier = Modifier, background: Color = C.bg, content: @Composable () -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize().background(background)) {
        val px = Px(maxWidth.value / 1280f, LocalDensity.current)
        CompositionLocalProvider(LocalPx provides px) { content() }
    }
}
