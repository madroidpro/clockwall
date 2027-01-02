package com.madroid.clockwall.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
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
/**
 * The colours of one look, dark or light. The wall always draws with [Palettes.Dark] (its sky or photos need dark
 * glass); Settings and the pages over the wall draw with the look picked in Settings → Clock & night → Appearance.
 * The palette travels with [Wall] ([LocalWall]), so [WallColors] and the kit's colours follow whichever is in force.
 */
@Immutable
class Palette(
    val isDark: Boolean,
    // The wall's names (WallColors)
    val text: Color, val mint: Color, val muted: Color, val bigMuted: Color, val blue: Color, val rain: Color,
    val background: Color, val night: Color, val sheet: Color, val line: Color, val line2: Color, val border: Color,
    val button: Color, val doneText: Color, val darkMint: Color, val batteryHigh: Color, val batteryMid: Color,
    val batteryLow: Color, val dateOnBig: Color, val dateOnC: Color, val panel: Color, val panelNight: Color,
    // Pages and Settings (the design kit)
    val bg: Color, val nav: Color, val navOn: Color, val pageText: Color, val navText: Color, val pageMuted: Color,
    val accent: Color, val onAccent: Color, val pageLine: Color, val ring: Color, val error: Color,
    /** Tiles and cards: [tile] a card, [tileFaint] a faint fill, [tileHi] a chip on a card, [track] a ring's track. */
    val tile: Color, val tileFaint: Color, val tileHi: Color, val track: Color, val tileLine: Color,
    val dash: Color, val hint: Color, val step: Color, val key: Color, val keyAlt: Color,
    /** Accent washes: [accentWash] today's column and banners, [accentFaint] a suggestion, [accentChip] an all-day chip. */
    val accentWash: Color, val accentFaint: Color, val accentChip: Color, val accentChipSoft: Color, val accentLine: Color,
    val amber: Color, val onAmber: Color, val amberWash: Color, val coral: Color, val coralWash: Color, val grey: Color,
    /** The dimmed wall behind a card (the wizard, the picker, the reminder). */
    val dim: Color,
    val milkDot: Color,
    /** One-off shades that keep the dark look exactly as it was: the meal page, the month grid, setup. */
    val mealAmber: Color, val mealToday: Color, val mealBanner: Color, val dimDeep: Color,
    val dayCell: Color, val eventChip: Color, val weekTile: Color,
    val setupOff: Color, val setupCard: Color, val setupLine: Color,
)

object Palettes {
    val Dark = Palette(
        isDark = true,
        text = Color(0xFFEEF2F3), mint = Color(0xFFA8D8CC), muted = Color(0xFF9FB3BD), bigMuted = Color(0xFFA9BCC5),
        blue = Color(0xFF9FD3F5), rain = Color(0xFF8FC1E6), background = Color(0xFF16222C), night = Color(0xFF06090C),
        sheet = Color(0xFF0F1A22), line = Color(0xFF243541), line2 = Color(0xFF36505F), border = Color(0xFF4B6577),
        button = Color(0xFF2A3D4B), doneText = Color(0xFF6F8793), darkMint = Color(0xFF10251F),
        batteryHigh = Color(0xFF8FDC8F), batteryMid = Color(0xFFF2D46B), batteryLow = Color(0xFFFF7B72),
        dateOnBig = Color(0xFFEEF6F4), dateOnC = Color(0xFFE2F3EE), panel = Color(0xCC0A1218), panelNight = Color(0xEB06090C),
        bg = Color(0xFF0F1A22), nav = Color(0xFF0B141A), navOn = Color(0xFF1F3340), pageText = Color(0xFFF2F6F7),
        navText = Color(0xFFC9D6DB), pageMuted = Color(0xFF8FA7B0), accent = Color(0xFFA8D8CC), onAccent = Color(0xFF10201C),
        pageLine = Color(0xFF22323D), ring = Color(0xFF4B6577), error = Color(0xFFFFB4A3),
        tile = Color(0x0DFFFFFF), tileFaint = Color(0x0AFFFFFF), tileHi = Color(0x14FFFFFF), track = Color(0x24FFFFFF),
        tileLine = Color(0xFF2C4150), dash = Color(0xFF36505F), hint = Color(0xFF6F8793), step = Color(0xFF2A3D4B),
        key = Color(0xFF1C2E3A), keyAlt = Color(0xFF1D2A33),
        accentWash = Color(0x24A8D8CC), accentFaint = Color(0x12A8D8CC), accentChip = Color(0xD9A8D8CC), accentChipSoft = Color(0x33A8D8CC),
        accentLine = Color(0xFF2C5A4E),
        amber = Color(0xFFF1C27D), onAmber = Color(0xFF1D1605), amberWash = Color(0x1FF4C15D), coral = Color(0xFFFF9B85),
        coralWash = Color(0x14FF8A7A), grey = Color(0xFF9FB3BD),
        dim = Color(0xB8060A0E), milkDot = Color(0xFFE6EDF0),
        mealAmber = Color(0xFFF4C15D), mealToday = Color(0x21A8D8CC), mealBanner = Color(0x1AA8D8CC), dimDeep = Color(0xCC060A0E),
        dayCell = Color(0x0BFFFFFF), eventChip = Color(0x12FFFFFF), weekTile = Color(0x0FFFFFFF),
        setupOff = Color(0xFF2F4452), setupCard = Color(0xFF152430), setupLine = Color(0xFF22323D),
    )

    /** docs/designs/Light*.dc.html: a pale page, white tiles with a hairline, a deeper green accent, darker amber and coral. */
    val Light = Palette(
        isDark = false,
        text = Color(0xFF15222B), mint = Color(0xFF2F7D6B), muted = Color(0xFF5F7781), bigMuted = Color(0xFF5F7781),
        blue = Color(0xFF1F6FA8), rain = Color(0xFF2A6FA0), background = Color(0xFFF4F6F5), night = Color(0xFF06090C),
        sheet = Color(0xFFF4F6F5), line = Color(0xFFDBE3E6), line2 = Color(0xFFC3CFD4), border = Color(0xFFB3C2C9),
        button = Color(0xFFE1E8EB), doneText = Color(0xFF8598A0), darkMint = Color(0xFFFFFFFF),
        batteryHigh = Color(0xFF2E8B3E), batteryMid = Color(0xFF9A7A00), batteryLow = Color(0xFFC2412D),
        dateOnBig = Color(0xFF15222B), dateOnC = Color(0xFF15222B), panel = Color(0xFFFFFFFF), panelNight = Color(0xFFFFFFFF),
        bg = Color(0xFFF4F6F5), nav = Color(0xFFE8EDEB), navOn = Color(0xFFD5E4DF), pageText = Color(0xFF15222B),
        navText = Color(0xFF3A4E57), pageMuted = Color(0xFF5F7781), accent = Color(0xFF2F7D6B), onAccent = Color(0xFFFFFFFF),
        pageLine = Color(0xFFDBE3E6), ring = Color(0xFFB3C2C9), error = Color(0xFFB3261E),
        tile = Color(0xFFFFFFFF), tileFaint = Color(0x0A14212A), tileHi = Color(0x1214212A), track = Color(0x2414212A),
        tileLine = Color(0xFFD2DCE0), dash = Color(0xFFB9C8CE), hint = Color(0xFF8598A0), step = Color(0xFFCFD9DD),
        key = Color(0xFFFFFFFF), keyAlt = Color(0xFFE8EDEB),
        accentWash = Color(0xFFE3F1EC), accentFaint = Color(0x0F2F7D6B), accentChip = Color(0xFF2F7D6B), accentChipSoft = Color(0x262F7D6B),
        accentLine = Color(0xFF9FCFC2),
        amber = Color(0xFFA86B00), onAmber = Color(0xFFFFFFFF), amberWash = Color(0xFFFBEFD6), coral = Color(0xFFC2412D),
        coralWash = Color(0xFFFBE4DF), grey = Color(0xFF8598A0),
        dim = Color(0x73060A0E), milkDot = Color(0xFFC3CED3),
        mealAmber = Color(0xFFA86B00), mealToday = Color(0xFFE3F1EC), mealBanner = Color(0xFFEAF4F0), dimDeep = Color(0x8C060A0E),
        dayCell = Color(0xFFFFFFFF), eventChip = Color(0xFFEEF2F3), weekTile = Color(0xFFFFFFFF),
        setupOff = Color(0xFFCFD9DD), setupCard = Color(0xFFFFFFFF), setupLine = Color(0xFFDBE3E6),
    )
}

/** The colours in force here: the wall's (always dark) or a page's (the picked look). */
object WallColors {
    private val p: Palette @Composable @ReadOnlyComposable get() = LocalWall.current.colors
    val text: Color @Composable @ReadOnlyComposable get() = p.text
    val mint: Color @Composable @ReadOnlyComposable get() = p.mint
    val muted: Color @Composable @ReadOnlyComposable get() = p.muted
    val bigMuted: Color @Composable @ReadOnlyComposable get() = p.bigMuted
    val blue: Color @Composable @ReadOnlyComposable get() = p.blue
    val rain: Color @Composable @ReadOnlyComposable get() = p.rain
    val background: Color @Composable @ReadOnlyComposable get() = p.background
    val night: Color @Composable @ReadOnlyComposable get() = p.night
    val sheet: Color @Composable @ReadOnlyComposable get() = p.sheet
    val line: Color @Composable @ReadOnlyComposable get() = p.line
    val line2: Color @Composable @ReadOnlyComposable get() = p.line2
    val border: Color @Composable @ReadOnlyComposable get() = p.border
    val button: Color @Composable @ReadOnlyComposable get() = p.button
    val doneText: Color @Composable @ReadOnlyComposable get() = p.doneText
    val darkMint: Color @Composable @ReadOnlyComposable get() = p.darkMint
    /** Battery badge: charge left above 75%, above 20%, and 20% or less. */
    val batteryHigh: Color @Composable @ReadOnlyComposable get() = p.batteryHigh
    val batteryMid: Color @Composable @ReadOnlyComposable get() = p.batteryMid
    val batteryLow: Color @Composable @ReadOnlyComposable get() = p.batteryLow
    val dateOnBig: Color @Composable @ReadOnlyComposable get() = p.dateOnBig
    val dateOnC: Color @Composable @ReadOnlyComposable get() = p.dateOnC
    /** rgba(10,18,24,.8), the panel behind events; darker at night. */
    @Composable @ReadOnlyComposable fun panel(night: Boolean) = if (night) p.panelNight else p.panel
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
class Wall(val widthDp: Float, val heightDp: Float, private val density: Density, val colors: Palette = Palettes.Dark) {
    /** The same sizes with another look. */
    fun withColors(p: Palette) = if (p === colors) this else Wall(widthDp, heightDp, density, p)
    fun vw(v: Float): Dp = (widthDp * v / 100f).dp
    fun vw(v: Double): Dp = vw(v.toFloat())
    fun sp(v: Float): TextUnit = with(density) { vw(v).toSp() }
    fun sp(v: Double): TextUnit = sp(v.toFloat())
    fun px(v: Float): Float = with(density) { vw(v).toPx() }
}

val LocalWall = staticCompositionLocalOf { Wall(1366f, 768f, Density(1f)) }

@Composable
fun ProvideWall(wall: Wall, content: @Composable () -> Unit) = CompositionLocalProvider(LocalWall provides wall, content = content)

/** The look picked for pages and Settings; the wall ignores it. Provided at the top of the app. */
val LocalPageColors = staticCompositionLocalOf { Palettes.Dark }

/**
 * The pages' look for [appearance] at [hour]: "auto" is light by day and dark in the night hours ([nightFrom] to
 * [nightTo], whether or not the wall dims), and while night is being previewed; "system" follows [systemDark].
 */
fun pagePalette(appearance: String, hour: Int, nightFrom: Int, nightTo: Int, previewNight: Boolean, systemDark: Boolean): Palette = when (appearance) {
    "light" -> Palettes.Light
    "dark" -> Palettes.Dark
    "system" -> if (systemDark) Palettes.Dark else Palettes.Light
    else -> if (previewNight || com.madroid.clockwall.sky.Sky.isNight(hour, true, nightFrom, nightTo)) Palettes.Dark else Palettes.Light
}

/** Sets the pages' look to [p] for everything in [content] (the app's root; tests). */
@Composable
fun ProvidePageColors(p: Palette, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalPageColors provides p, LocalWall provides LocalWall.current.withColors(p), content = content)

/** Draws [content] with the pages' look: used for everything over the wall (overlays, cards, the timer's screens). */
@Composable
fun PageColors(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalWall provides LocalWall.current.withColors(LocalPageColors.current), content = content)

/** Text style at [sizeVw] vw, with CSS-like line height (1.2 unless given). */
fun Wall.text(
    sizeVw: Float,
    color: Color = colors.text,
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
