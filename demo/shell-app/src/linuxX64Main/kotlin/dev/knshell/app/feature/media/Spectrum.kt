@file:OptIn(ExperimentalForeignApi::class)

package dev.knshell.app.feature.media

import androidx.compose.runtime.Composable
import dev.knshell.app.ui.Effect
import dev.knshell.app.ui.effectStops
import dev.knshell.compose.Canvas
import dev.knshell.compose.Color
import dev.knshell.compose.Modifier
import kn.gtk._cairo_line_cap
import kn.gtk.cairo_arc
import kn.gtk.cairo_close_path
import kn.gtk.cairo_curve_to
import kn.gtk.cairo_fill
import kn.gtk.cairo_line_to
import kn.gtk.cairo_move_to
import kn.gtk.cairo_new_path
import kn.gtk.cairo_new_sub_path
import kn.gtk.cairo_pattern_add_color_stop_rgba
import kn.gtk.cairo_pattern_create_linear
import kn.gtk.cairo_pattern_destroy
import kn.gtk.cairo_set_line_cap
import kn.gtk.cairo_set_line_width
import kn.gtk.cairo_set_source
import kn.gtk.cairo_set_source_rgba
import kn.gtk.cairo_stroke
import kn.gtk.cairo_t
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.math.PI
import kotlin.math.max
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How a spectrum is drawn. */
@Serializable
enum class SpectrumStyle {
    /** Bars from the bottom, like an equaliser. */
    @SerialName("bars") Bars,

    /** Bars from the middle, up and down. */
    @SerialName("mirror") Mirror,

    /** A smooth line through the levels. */
    @SerialName("curve") Curve,

    /** The same line, filled down to the bottom. */
    @SerialName("wave") Wave,
}

/** The size and looks of a drawn spectrum. */
data class SpectrumLook(
    val style: SpectrumStyle,
    val barWidth: Int,
    val gap: Int,
    val height: Int,
    val effect: Effect,
    val color: Color,
    val accent: Color,
)

/** The width of [bars] bars of [look]. */
fun spectrumWidth(bars: Int, look: SpectrumLook): Int = bars * look.barWidth + (bars - 1).coerceAtLeast(0) * look.gap

/** [levels] (each 0..1) drawn as [look] says; `pulse` follows the mean of the levels. */
@Composable
fun SpectrumDrawing(levels: DoubleArray, look: SpectrumLook, modifier: Modifier = Modifier) {
    val width = spectrumWidth(levels.size, look)
    // A new lambda each time the levels change is what asks the canvas to redraw.
    Canvas(width, look.height, modifier) { cr, w, h ->
        drawSpectrum(cr, w.toDouble(), h.toDouble(), levels, look)
    }
}

private fun drawSpectrum(cr: CPointer<cairo_t>, w: Double, h: Double, levels: DoubleArray, look: SpectrumLook) {
    if (levels.isEmpty()) return
    val glow = when (look.effect) {
        Effect.Glow -> GLOW_ALPHA
        Effect.Pulse -> 0.15 + 0.6 * levels.average()
        else -> 0.0
    }
    // A glow is the shape drawn wider and fainter under the shape itself.
    if (glow > 0.0) {
        setColor(cr, look.color, glow)
        shape(cr, w, h, levels, look, grow = GLOW_GROW)
    }
    setSource(cr, w, look)
    shape(cr, w, h, levels, look, grow = 0.0)
}

/** The colour, or the gradient of the effect, from left to right. */
private fun setSource(cr: CPointer<cairo_t>, w: Double, look: SpectrumLook) {
    val stops = effectStops(look.effect, look.color, look.accent)
    if (stops == null) {
        setColor(cr, look.color, 1.0)
        return
    }
    val pattern = cairo_pattern_create_linear(0.0, 0.0, w, 0.0) ?: return
    for ((color, at) in stops) {
        cairo_pattern_add_color_stop_rgba(pattern, at.toDouble(), color.r / 255.0, color.g / 255.0, color.b / 255.0, color.alpha.toDouble())
    }
    cairo_set_source(cr, pattern)
    cairo_pattern_destroy(pattern)
}

private fun setColor(cr: CPointer<cairo_t>, color: Color, alpha: Double) =
    cairo_set_source_rgba(cr, color.r / 255.0, color.g / 255.0, color.b / 255.0, color.alpha * alpha)

/** The shape of [look]'s style, filled or stroked; [grow] widens it for a glow. */
private fun shape(cr: CPointer<cairo_t>, w: Double, h: Double, levels: DoubleArray, look: SpectrumLook, grow: Double) {
    cairo_new_path(cr)
    val bar = look.barWidth.toDouble()
    val step = bar + look.gap
    when (look.style) {
        SpectrumStyle.Bars, SpectrumStyle.Mirror -> {
            val mirror = look.style == SpectrumStyle.Mirror
            levels.forEachIndexed { i, level ->
                // At least a dot, so silence still shows where the bars are.
                val height = max(bar, level * h) + grow * 2
                val top = if (mirror) (h - height) / 2 else h - height + grow
                roundedBar(cr, i * step - grow, top, bar + grow * 2, height)
            }
            cairo_fill(cr)
        }
        SpectrumStyle.Curve, SpectrumStyle.Wave -> {
            val line = CURVE_WIDTH + grow * 2
            val xs = DoubleArray(levels.size) { i -> if (levels.size == 1) w / 2 else i * (w - bar) / (levels.size - 1) + bar / 2 }
            val ys = DoubleArray(levels.size) { i -> h - line / 2 - levels[i] * (h - line) }
            smoothLine(cr, xs, ys)
            if (look.style == SpectrumStyle.Wave) {
                cairo_line_to(cr, xs.last(), h)
                cairo_line_to(cr, xs.first(), h)
                cairo_close_path(cr)
                cairo_fill(cr)
            } else {
                cairo_set_line_width(cr, line)
                cairo_set_line_cap(cr, _cairo_line_cap.CAIRO_LINE_CAP_ROUND)
                cairo_stroke(cr)
            }
        }
    }
}

/** A bar with round ends, as wide as it is round. */
private fun roundedBar(cr: CPointer<cairo_t>, x: Double, y: Double, width: Double, height: Double) {
    val r = minOf(width, height) / 2
    cairo_new_sub_path(cr)
    cairo_arc(cr, x + width - r, y + r, r, -PI / 2, 0.0)
    cairo_arc(cr, x + width - r, y + height - r, r, 0.0, PI / 2)
    cairo_arc(cr, x + r, y + height - r, r, PI / 2, PI)
    cairo_arc(cr, x + r, y + r, r, PI, 3 * PI / 2)
    cairo_close_path(cr)
}

/** A smooth line through the points (Catmull-Rom as Bézier curves). */
private fun smoothLine(cr: CPointer<cairo_t>, xs: DoubleArray, ys: DoubleArray) {
    cairo_move_to(cr, xs[0], ys[0])
    for (i in 0 until xs.size - 1) {
        val x0 = xs[maxOf(i - 1, 0)]
        val y0 = ys[maxOf(i - 1, 0)]
        val x3 = xs[minOf(i + 2, xs.size - 1)]
        val y3 = ys[minOf(i + 2, xs.size - 1)]
        cairo_curve_to(
            cr,
            xs[i] + (xs[i + 1] - x0) / 6, ys[i] + (ys[i + 1] - y0) / 6,
            xs[i + 1] - (x3 - xs[i]) / 6, ys[i + 1] - (y3 - ys[i]) / 6,
            xs[i + 1], ys[i + 1],
        )
    }
}

private const val GLOW_ALPHA = 0.35
private const val GLOW_GROW = 1.5
private const val CURVE_WIDTH = 2.0
