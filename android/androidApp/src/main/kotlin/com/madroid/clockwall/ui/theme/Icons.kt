package com.madroid.clockwall.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp

/**
 * The web version's line icons (ICONS in clock-wall.html), on a 24×24 grid, stroked 1.6 wide with
 * round ends. SVG circles and rectangles are written as paths; the snow dots are drawn thicker.
 */
object WallIcons {
    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"
    private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

    private const val CLOUD_LOW = "M7 14h10a4 4 0 0 0 .5-7.97A6 6 0 0 0 6.1 5.6 4.2 4.2 0 0 0 7 14z"

    /** Each icon: its paths, and the snow dots (drawn at stroke 2.4). */
    val paths: Map<String, Pair<List<String>, List<String>>> = mapOf(
        "sun" to (listOf(circle(12f, 12f, 4f), "M12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4") to emptyList()),
        "moon" to (listOf("M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z") to emptyList()),
        "partly" to (listOf(circle(8.5f, 8.5f, 3f), "M8.5 2.5V4M2.5 8.5H4M4.3 4.3l1 1M12.7 4.3l-1 1", "M9 19h8.5a3.5 3.5 0 0 0 .4-6.98A5 5 0 0 0 8.6 12.7 3.2 3.2 0 0 0 9 19z") to emptyList()),
        "cloud" to (listOf("M7 18h10a4 4 0 0 0 .5-7.97A6 6 0 0 0 6.1 9.6 4.2 4.2 0 0 0 7 18z") to emptyList()),
        "fog" to (listOf("M7 11h10a3.5 3.5 0 0 0 .3-6.98A5.5 5.5 0 0 0 6.6 4.3 3.4 3.4 0 0 0 7 11z", "M4 15h16M6 18.5h12M8 22h8") to emptyList()),
        "rain" to (listOf(CLOUD_LOW, "M8.5 17l-1 3M12.5 17l-1 3M16.5 17l-1 3") to emptyList()),
        "storm" to (listOf(CLOUD_LOW, "M12.5 15.5l-2 3h3l-2 3.5") to emptyList()),
        "snow" to (listOf(CLOUD_LOW) to listOf("M8 18h.01M12 18h.01M16 18h.01M10 21h.01M14 21h.01")),
        "list" to (listOf("M10 6.5h10M10 12h10M10 17.5h10", "M3.5 6.5l1.4 1.4 2.6-2.8M3.5 12l1.4 1.4 2.6-2.8M3.5 17.5l1.4 1.4 2.6-2.8") to emptyList()),
        "cal" to (listOf(rect(3.5f, 5f, 17f, 15f, 2f), "M3.5 10h17M8 3v4M16 3v4") to emptyList()),
        "gift" to (listOf(rect(3.5f, 9f, 17f, 11f, 1.5f), "M2.5 6h19v3h-19zM12 6v14M12 6c-1.5-3-5-3-5-1s3 1 5 1zM12 6c1.5-3 5-3 5-1s-3 1-5 1z") to emptyList()),
        "tick" to (listOf("M5 12.5l4.5 4.5L19 7.5") to emptyList()),
        "back" to (listOf("M15 6l-6 6 6 6") to emptyList()),
    )

    private val parsed = HashMap<String, Pair<List<Path>, List<Path>>>()

    fun get(name: String): Pair<List<Path>, List<Path>> = parsed.getOrPut(name) {
        val (p, dots) = paths[name] ?: paths.getValue("cloud")
        p.map { PathParser().parsePathString(it).toPath() } to dots.map { PathParser().parsePathString(it).toPath() }
    }
}

@Composable
fun WallIcon(name: String, size: Dp, color: Color = WallColors.text, strokeWidth: Float = 1.6f, modifier: Modifier = Modifier) {
    val (paths, dots) = remember(name) { WallIcons.get(name) }
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        scale(k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            paths.forEach { drawPath(it, color, style = stroke) }
            val dotStroke = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            dots.forEach { drawPath(it, color, style = dotStroke) }
        }
    }
}
