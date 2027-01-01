package com.madroid.clockwall.ui.scenes

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import com.madroid.clockwall.model.DAY_MS
import com.madroid.clockwall.sky.LightState
import com.madroid.clockwall.sky.Rgb
import com.madroid.clockwall.sky.Sky
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/** One thing to draw in a scene, on the web version's 1366×768 canvas. */
sealed interface SceneOp {
    data class Fill(val d: String, val color: Rgb, val alpha: Float = 1f) : SceneOp
    data class Line(val d: String, val color: Rgb, val width: Float, val alpha: Float) : SceneOp
    data class Dot(val x: Float, val y: Float, val r: Float, val color: Rgb, val alpha: Float) : SceneOp
}

/** A whole scene: the sky gradient and what's drawn over it. */
data class SceneArt(val top: Rgb, val bottom: Rgb, val ops: List<SceneOp>)

/**
 * The built-in scenes, ported from SCENES in ClockWall/clock-wall.html. Path strings are built the
 * same way, so the pictures match; StrictMath.sin matches JavaScript's Math.sin, so stars and pines
 * land in the same places.
 */
object Scenes {
    val NAMES = listOf("Misty hills", "Lake", "Starry night", "Seaside", "Pine forest", "Dunes")
    /** The scenes Follow the sun picks from (the starry night only shows after dark). */
    val DAY_IDS = listOf(0, 1, 3, 4, 5)
    const val STARRY = 2
    private val MOON = Rgb.of("#f4ecd2")
    private val WHITE = Rgb(255, 255, 255)

    fun allowed(n: Int, light: LightState) = n != STARRY || light.light < 0.5

    /** The scene for Follow the sun: the chosen one, or a different one each day. */
    fun chosen(scenePick: String, midnight: Long): Int =
        scenePick.toIntOrNull() ?: DAY_IDS[(floor(midnight / DAY_MS.toDouble()).toLong() % DAY_IDS.size).toInt()]

    private fun seeded(n: Int): Double {
        val x = StrictMath.sin(n * 9301.0 + 49297) * 233280
        return x - floor(x)
    }

    private fun fmt(v: Double): String = if (v == floor(v) && abs(v) < 1e15) v.toLong().toString() else v.toString()

    private fun stars(count: Int, maxY: Int, groupAlpha: Float): List<SceneOp> = (0 until count).map { i ->
        SceneOp.Dot(
            Math.round(seeded(i) * 1366).toFloat(), Math.round(seeded(i + 500) * maxY).toFloat(),
            (seeded(i + 900) * 1.4 + 0.4).toFloat(), WHITE, ((seeded(i + 1300) * 0.6 + 0.3) * groupAlpha).toFloat(),
        )
    }

    private fun pines(y: Int, h: Int, step: Int, color: Rgb, seed: Int): List<SceneOp> {
        val out = mutableListOf<SceneOp>()
        var x = -20
        var i = 0
        while (x < 1400) {
            val hh = h * (0.7 + seeded(seed + i) * 0.5)
            val yy = y + seeded(seed + i + 50) * 30
            out += SceneOp.Fill("M$x ${fmt(yy - hh)} L${fmt(x - hh * 0.28)} ${fmt(yy)} L${fmt(x + hh * 0.28)} ${fmt(yy)}Z", color)
            x += step; i++
        }
        return out
    }

    /** Light on water under the sun or moon. */
    private fun glints(s: LightState, y0: Int, color: Rgb): List<SceneOp> {
        val w = if (s.isSun) 1 - sin(PI * s.p) * 0.6 else 0.6
        return (0 until 4).map { i ->
            val half = (140 - i * 30) * w
            val y = y0 + i * 40
            SceneOp.Line("M${fmt(s.x - half)} $y H${fmt(s.x + half)}", color, 5f, (0.5 - i * 0.08).toFloat())
        }
    }

    /** The moon: a faint halo and disc, and the lit part for the phase. */
    fun moon(x: Int, y: Int, r: Int, phase: Double): List<SceneOp> {
        val out = mutableListOf<SceneOp>(
            SceneOp.Dot(x.toFloat(), y.toFloat(), r * 1.9f, MOON, 0.07f),
            SceneOp.Dot(x.toFloat(), y.toFloat(), r.toFloat(), MOON, 0.14f),
        )
        val shape = Sky.moonShape(phase)
        if (shape.visible) {
            val rx = "%.1f".format(java.util.Locale.ROOT, abs(cos(2 * PI * phase)) * r)
            val top = "$x ${y - r}"
            val bot = "$x ${y + r}"
            out += SceneOp.Fill("M$top A$r $r 0 0 ${shape.outerSweep} $bot A$rx $r 0 0 ${shape.innerSweep} ${top}Z", MOON)
        }
        return out
    }

    private fun sky(s: LightState, moonPhase: Double): List<SceneOp> {
        val out = mutableListOf<SceneOp>()
        if (s.stars > 0.01) out += stars(140, 470, (Math.round(s.stars * 100) / 100.0).toFloat())
        if (s.isSun) {
            out += SceneOp.Dot(s.x.toFloat(), s.y.toFloat(), 110f, s.sunColor, 0.18f)
            out += SceneOp.Dot(s.x.toFloat(), s.y.toFloat(), 56f, s.sunColor, 1f)
        } else {
            out += moon(s.x, s.y, 40, moonPhase)
        }
        return out
    }

    /** Each scene keeps a little of its own sky colour by day. */
    private fun skyScene(s: LightState, moonPhase: Double, ownTop: String, ownBot: String, body: List<SceneOp>): SceneArt {
        val d = 0.35 * s.day
        return SceneArt(Sky.mix(s.top, Rgb.of(ownTop), d), Sky.mix(s.bottom, Rgb.of(ownBot), d), sky(s, moonPhase) + body)
    }

    private fun rect(y: Int, h: Int) = "M0 $y H1366 V${y + h} H0Z"

    fun art(n: Int, s: LightState, moonPhase: Double): SceneArt {
        fun t(hex: String) = s.tone(hex)
        return when (n) {
            0 -> skyScene(s, moonPhase, "#5b7896", "#ebbd92", listOf(
                SceneOp.Fill("M0 430 Q200 340 420 400 T860 360 T1366 400 V768 H0Z", t("#8a9cb0")),
                SceneOp.Fill("M0 490 Q260 410 520 470 T1040 440 T1366 470 V768 H0Z", t("#647f90")),
                SceneOp.Fill("M0 560 Q300 480 640 545 T1366 520 V768 H0Z", t("#41625f")),
                SceneOp.Fill("M0 640 Q380 560 760 625 T1366 610 V768 H0Z", t("#2b4a43")),
                SceneOp.Line("M0 600 Q380 540 760 590 M0 620 Q380 560 760 610", t("#4f7a63"), 3f, 0.5f),
                SceneOp.Fill("M0 700 Q420 650 900 705 T1366 690 V768 H0Z", t("#1b332e")),
            ))
            1 -> skyScene(s, moonPhase, "#283a5e", "#e3895b", listOf(
                SceneOp.Fill("M0 470 L180 380 L330 450 L520 340 L700 455 L880 360 L1080 440 L1240 370 L1366 430 V520 H0Z", t("#5a5f86")),
                SceneOp.Fill("M0 500 L240 430 L460 495 L760 420 L1040 490 L1366 440 V520 H0Z", t("#3f4470")),
                SceneOp.Fill(rect(520, 248), Sky.mix(t("#2a3a5c"), s.bottom, 0.25)),
            ) + glints(s, 560, if (s.isSun) s.sunColor else MOON) + pines(540, 90, 46, t("#1c2742"), 7))
            2 -> SceneArt(Rgb.of("#0b1430"), Rgb.of("#2c3c6d"), stars(140, 470, 1f) + moon(s.x, s.y, 44, moonPhase) + listOf(
                SceneOp.Fill("M0 520 Q300 430 640 500 T1366 470 V768 H0Z", Rgb.of("#17244a")),
                SceneOp.Fill("M0 610 Q420 520 820 600 T1366 580 V768 H0Z", Rgb.of("#101a36")),
                SceneOp.Fill("M0 690 Q460 630 960 690 T1366 680 V768 H0Z", Rgb.of("#0a1124")),
            ))
            3 -> {
                val wave = (0.3 + 0.7 * s.light).toFloat()
                skyScene(s, moonPhase, "#7fb6d6", "#f5e0bf", listOf<SceneOp>(SceneOp.Fill(rect(460, 308), t("#4d93ba"))) +
                    glints(s, 480, if (s.isSun) s.sunColor else MOON) + listOf(
                    SceneOp.Fill(rect(540, 228), t("#33779f")),
                    SceneOp.Fill(rect(620, 148), t("#245c80")),
                    SceneOp.Line("M0 500 Q60 490 120 500 T240 500 T360 500 T480 500 T600 500 T720 500 T840 500 T960 500 T1080 500 T1200 500 T1320 500 T1440 500", WHITE, 2f, 0.35f * wave),
                    SceneOp.Line("M0 585 Q80 572 160 585 T320 585 T480 585 T640 585 T800 585 T960 585 T1120 585 T1280 585 T1440 585", WHITE, 2f, 0.3f * wave),
                    SceneOp.Fill("M0 700 Q400 660 760 700 T1366 690 V768 H0Z", t("#1b4864")),
                    SceneOp.Fill("M980 768 Q1120 650 1366 640 V768Z", t("#d8bf95")),
                ))
            }
            4 -> skyScene(s, moonPhase, "#a7c4c2", "#ebe3c8", listOf<SceneOp>(
                SceneOp.Fill("M0 420 Q260 350 560 410 T1366 380 V768 H0Z", t("#85a59c")),
                SceneOp.Fill("M0 500 Q320 430 700 490 T1366 470 V768 H0Z", t("#628779")),
            ) + pines(520, 130, 38, t("#3f6a5a"), 31) + SceneOp.Fill(rect(530, 238), t("#3f6a5a")) +
                pines(640, 170, 52, t("#22423a"), 73) + SceneOp.Fill(rect(650, 118), t("#1a342d")))
            else -> skyScene(s, moonPhase, "#e9a26f", "#f7dbad", listOf(
                SceneOp.Fill("M0 470 Q300 400 620 460 T1366 430 V768 H0Z", t("#d68a52")),
                SceneOp.Fill("M0 560 Q380 470 760 545 T1366 520 V768 H0Z", t("#b8673a")),
                SceneOp.Fill("M0 650 Q420 560 900 640 T1366 620 V768 H0Z", t("#8a4527")),
                SceneOp.Fill("M0 720 Q480 660 1000 715 T1366 705 V768 H0Z", t("#5e2c19")),
            ))
        }
    }

    /**
     * Where a point of the 1366×768 scene lands on a [w]×[h] screen, with the scene scaled to cover
     * the screen and centred, as SVG's "xMidYMid slice".
     */
    fun toScreen(x: Float, y: Float, w: Float, h: Float): Offset {
        val k = max(w / Sky.REF_W, h / Sky.REF_H)
        return Offset((w - Sky.REF_W * k) / 2 + x * k, (h - Sky.REF_H * k) / 2 + y * k)
    }
}

private fun Rgb.color(alpha: Float = 1f) = Color(r, g, b, (alpha * 255).toInt().coerceIn(0, 255))

/** Draws a scene so it covers the whole area, centred. */
@Composable
fun SceneCanvas(art: SceneArt, modifier: Modifier = Modifier) {
    val parsed = remember(art) {
        art.ops.map { op ->
            when (op) {
                is SceneOp.Fill -> op to PathParser().parsePathString(op.d).toPath()
                is SceneOp.Line -> op to PathParser().parsePathString(op.d).toPath()
                is SceneOp.Dot -> op to Path()
            }
        }
    }
    Canvas(modifier) {
        val k = max(size.width / Sky.REF_W, size.height / Sky.REF_H)
        val dx = (size.width - Sky.REF_W * k) / 2
        val dy = (size.height - Sky.REF_H * k) / 2
        withTransform({ translate(dx, dy); scale(k, k, Offset.Zero) }) {
            drawRect(Brush.verticalGradient(listOf(art.top.color(), art.bottom.color()), 0f, Sky.REF_H.toFloat()),
                size = androidx.compose.ui.geometry.Size(Sky.REF_W.toFloat(), Sky.REF_H.toFloat()))
            for ((op, path) in parsed) {
                when (op) {
                    is SceneOp.Fill -> drawPath(path, op.color.color(op.alpha))
                    is SceneOp.Line -> drawPath(path, op.color.color(op.alpha), style = Stroke(op.width))
                    is SceneOp.Dot -> drawCircle(op.color.color(op.alpha), op.r, Offset(op.x, op.y))
                }
            }
        }
    }
}
