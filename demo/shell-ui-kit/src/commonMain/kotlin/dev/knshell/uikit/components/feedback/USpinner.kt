@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package dev.knshell.uikit.components.feedback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import dev.knshell.compose.Canvas
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Semantics
import dev.knshell.compose.semantics
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.colorSet
import dev.knshell.uikit.core.metrics
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme
import kn.gtk.cairo_arc
import kn.gtk.cairo_new_path
import kn.gtk.cairo_set_line_width
import kn.gtk.cairo_set_source_rgba
import kn.gtk.cairo_stroke
import kotlin.math.PI

/** Slots of [USpinner] an application can restyle. */
data class USpinnerUi(
    /** The spinner itself. */
    val base: Modifier = Modifier,
)

data class USpinnerDefaults(
    val color: UColor = UColor.Primary,
    val size: USize = USize.Md,
    /** What a screen reader says when the spinner gives no label of its own. */
    val label: String = "Loading",
    val ui: USpinnerUi = USpinnerUi(),
) : UComponentDefaults

/** The spinner defaults of the current theme. */
@Composable
fun uSpinnerDefaults(): USpinnerDefaults = UTheme.config.find() ?: USpinnerDefaults()

/** Length of the drawn arc: three quarters of a turn. */
private val SWEEP = 1.5 * PI

/** Time of one full turn. */
private const val TURN_NANOS = 900_000_000L

/** Thickness of the arc, in pixels, for an icon of [icon] pixels. */
private fun strokeFor(icon: Int): Int = maxOf(2, icon / 8)

/**
 * A busy indicator: an arc of about three quarters of a circle. It turns while `motion.animate` is
 * on and stands still otherwise. It is a status that is busy, so a screen reader announces
 * [accessibleLabel] and reads it as work in progress.
 */
@Composable
fun USpinner(
    modifier: Modifier = Modifier,
    color: UColor = uSpinnerDefaults().color,
    size: USize = uSpinnerDefaults().size,
    accessibleLabel: String = uSpinnerDefaults().label,
    ui: USpinnerUi = USpinnerUi(),
) {
    val tokens = UTheme.tokens
    val themed = uSpinnerDefaults().ui
    val icon = size.metrics.icon
    val turning = tokens.motion.animate
    var turn by remember { mutableStateOf(0.0) }
    LaunchedEffect(turning) {
        if (turning) {
            while (true) {
                withFrameNanos { nanos -> turn = (nanos % TURN_NANOS).toDouble() / TURN_NANOS * 2 * PI }
            }
        }
    }
    // Read in composition, so that a new turn makes a new draw lambda and the canvas is redrawn.
    val start = turn - PI / 2
    val stroke = strokeFor(icon)
    val ink = tokens.colors.colorSet(color).text

    Canvas(
        icon,
        icon,
        modifier = Modifier
            .semantics(Semantics(role = Role.Status, label = accessibleLabel, busy = true))
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) { cairo, width, height ->
        val radius = (minOf(width, height) - stroke) / 2.0
        cairo_new_path(cairo)
        cairo_arc(cairo, width / 2.0, height / 2.0, radius, start, start + SWEEP)
        cairo_set_line_width(cairo, stroke.toDouble())
        cairo_set_source_rgba(cairo, ink.r / 255.0, ink.g / 255.0, ink.b / 255.0, ink.alpha.toDouble())
        cairo_stroke(cairo)
    }
}
