package dev.knshell.app.ui

import androidx.compose.runtime.Composable
import dev.knshell.compose.Color
import dev.knshell.compose.Modifier
import dev.knshell.compose.glow
import dev.knshell.compose.gradientStops
import dev.knshell.uikit.core.uFill
import dev.knshell.uikit.core.withAlpha
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * An effect on the fill of a widget, in two colours of the theme (the widget's colour and an accent):
 *
 * - `none`: the colour alone;
 * - `gradient`: from the colour to the accent;
 * - `glow`: a soft glow of the colour around it;
 * - `pulse`: a glow that grows with a level, such as the loudness of the music.
 */
@Serializable
enum class Effect {
    @SerialName("none") None,
    @SerialName("gradient") Gradient,
    @SerialName("glow") Glow,
    @SerialName("pulse") Pulse,
}

/** The gradient of [effect] as stops, or `null` for an effect without one; it paints a CSS fill and a Cairo drawing alike. */
fun effectStops(effect: Effect, color: Color, accent: Color): List<Pair<Color, Float>>? =
    if (effect == Effect.Gradient) listOf(color to 0f, accent to 1f) else null

/**
 * Fills the receiver with [color] as [effect] says, rounded by [radius], with a one pixel [border]
 * when given. [level] (0..1) drives the pulse.
 */
@Composable
fun Modifier.effectFill(
    effect: Effect,
    color: Color,
    accent: Color,
    radius: Int,
    level: Float = 0f,
    border: Color? = null,
): Modifier {
    val base = uFill(color, border = border, radius = radius)
    val stops = effectStops(effect, color, accent)
    return when {
        stops != null -> base.gradientStops(*stops.toTypedArray(), angleDeg = 90f)
        effect == Effect.Glow -> base.glow(color.withAlpha(GLOW_ALPHA), blur = GLOW_BLUR)
        effect == Effect.Pulse -> {
            val strength = level.coerceIn(0f, 1f)
            base.glow(color.withAlpha(0.2f + 0.6f * strength), blur = (4 + 14 * strength).toInt())
        }
        else -> base
    }
}

private const val GLOW_ALPHA = 0.7f
private const val GLOW_BLUR = 10
