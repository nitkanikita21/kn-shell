@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package dev.knshell.uikit.components.element

import androidx.compose.runtime.Composable
import dev.knshell.compose.Canvas
import dev.knshell.compose.Color
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Semantics
import dev.knshell.compose.semantics
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.colorSet
import dev.knshell.uikit.core.withAlpha
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme
import kn.gtk.cairo_arc
import kn.gtk.cairo_close_path
import kn.gtk.cairo_fill
import kn.gtk.cairo_line_to
import kn.gtk.cairo_move_to
import kn.gtk.cairo_set_line_width
import kn.gtk.cairo_set_source_rgba
import kn.gtk.cairo_stroke
import kotlin.math.PI

/** Slots of [USparkline] an application can restyle. */
data class USparklineUi(
    /** The sparkline itself. */
    val base: Modifier = Modifier,
)

data class USparklineDefaults(
    val color: UColor = UColor.Primary,
    val ui: USparklineUi = USparklineUi(),
) : UComponentDefaults

/** The sparkline defaults of the current theme. */
@Composable
fun uSparklineDefaults(): USparklineDefaults = UTheme.config.find() ?: USparklineDefaults()

/** Opacity of the faint fill under the line. */
private const val WASH_ALPHA = 0.12f

/** Room between the drawing and its edges, so the dot is not cut off. */
private const val INSET = 4.0

/** Radius of the dot on the last value. */
private const val DOT_RADIUS = 3.0

/**
 * A small line chart without axes: [values] in order, left to right, as a line over a faint fill,
 * with a dot on the last value. Each value is scaled from [min]..[max] to the height, clamped.
 * Fewer than two values draw nothing.
 *
 * The image is named by [accessibleLabel]; the values themselves are not read out.
 */
@Composable
fun USparkline(
    values: List<Float>,
    modifier: Modifier = Modifier,
    width: Int = 120,
    height: Int = 32,
    min: Float = 0f,
    max: Float = 1f,
    color: UColor = uSparklineDefaults().color,
    accessibleLabel: String? = null,
    ui: USparklineUi = USparklineUi(),
) {
    require(max > min) { "a USparkline needs a max above its min" }
    val tokens = UTheme.tokens
    val themed = uSparklineDefaults().ui
    val ink = tokens.colors.colorSet(color).text
    val wash = ink.withAlpha(WASH_ALPHA)
    // Each value as a share of the height, from 0 at the bottom to 1 at the top.
    val shares = values.map { ((it - min) / (max - min)).coerceIn(0f, 1f) }

    Canvas(
        width,
        height,
        modifier = Modifier
            .semantics(Semantics(role = Role.Img, label = accessibleLabel))
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) { cairo, w, h ->
        if (shares.size >= 2) {
            val step = (w - 2 * INSET) / (shares.size - 1)
            val last = shares.lastIndex
            fun x(index: Int) = INSET + index * step
            fun y(index: Int) = INSET + (1 - shares[index]) * (h - 2 * INSET)
            fun paint(c: Color) = cairo_set_source_rgba(cairo, c.r / 255.0, c.g / 255.0, c.b / 255.0, c.alpha.toDouble())

            cairo_move_to(cairo, x(0), h.toDouble())
            shares.indices.forEach { cairo_line_to(cairo, x(it), y(it)) }
            cairo_line_to(cairo, x(last), h.toDouble())
            cairo_close_path(cairo)
            paint(wash)
            cairo_fill(cairo)

            cairo_move_to(cairo, x(0), y(0))
            shares.indices.forEach { cairo_line_to(cairo, x(it), y(it)) }
            cairo_set_line_width(cairo, 2.0)
            paint(ink)
            cairo_stroke(cairo)

            cairo_arc(cairo, x(last), y(last), DOT_RADIUS, 0.0, 2 * PI)
            cairo_fill(cairo)
        }
    }
}
