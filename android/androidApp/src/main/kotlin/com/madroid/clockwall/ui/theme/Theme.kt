package com.madroid.clockwall.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.R

/** The web version's colours. */
object WallColors {
    val text = Color(0xFFEEF2F3)
    val mint = Color(0xFFA8D8CC)
    val muted = Color(0xFF9FB3BD)
    val bigMuted = Color(0xFFA9BCC5)
    val blue = Color(0xFF9FD3F5)
    val rain = Color(0xFF8FC1E6)
    val background = Color(0xFF16222C)
    val night = Color(0xFF06090C)
    val sheet = Color(0xFF0F1A22)
    val line = Color(0xFF243541)
    val line2 = Color(0xFF36505F)
    val border = Color(0xFF4B6577)
    val button = Color(0xFF2A3D4B)
    val doneText = Color(0xFF6F8793)
    val darkMint = Color(0xFF10251F)
    /** Battery badge: charge left above 75%, above 20%, and 20% or less. */
    val batteryHigh = Color(0xFF8FDC8F)
    val batteryMid = Color(0xFFF2D46B)
    val batteryLow = Color(0xFFFF7B72)
    val dateOnBig = Color(0xFFEEF6F4)
    val dateOnC = Color(0xFFE2F3EE)
    /** rgba(10,18,24,.8), the panel behind events; darker at night. */
    fun panel(night: Boolean) = if (night) Color(0xEB06090C) else Color(0xCC0A1218)
}

/** Inter, bundled with the app: nothing is downloaded at run time. */
val Inter = FontFamily(
    Font(R.font.inter_light, FontWeight.Light),
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

/**
 * Turns the web version's vw units (percent of the screen width) into dp and text sizes.
 * Text sizes ignore the tablet's font-size setting, so layouts never overflow the wall.
 */
@Immutable
class Wall(val widthDp: Float, val heightDp: Float, private val density: Density) {
    fun vw(v: Float): Dp = (widthDp * v / 100f).dp
    fun vw(v: Double): Dp = vw(v.toFloat())
    fun sp(v: Float): TextUnit = with(density) { vw(v).toSp() }
    fun sp(v: Double): TextUnit = sp(v.toFloat())
    fun px(v: Float): Float = with(density) { vw(v).toPx() }
}

val LocalWall = staticCompositionLocalOf { Wall(1366f, 768f, Density(1f)) }

@Composable
fun ProvideWall(wall: Wall, content: @Composable () -> Unit) = CompositionLocalProvider(LocalWall provides wall, content = content)

/** Text style at [sizeVw] vw, with CSS-like line height (1.2 unless given). */
fun Wall.text(
    sizeVw: Float,
    color: Color = WallColors.text,
    weight: FontWeight = FontWeight.Normal,
    lineHeight: Float = 1.2f,
    shadow: Shadow? = null,
): TextStyle = TextStyle(
    fontFamily = Inter,
    fontSize = sp(sizeVw),
    fontWeight = weight,
    color = color,
    lineHeight = sp(sizeVw * lineHeight),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    shadow = shadow,
)

/** The clock's shadow, as `text-shadow: 0 2px 14px rgba(0,0,0,.4)`. */
fun clockShadow(big: Boolean): Shadow =
    if (big) Shadow(Color(0x73000000), Offset(0f, 4f), 36f) else Shadow(Color(0x66000000), Offset(0f, 4f), 28f)
