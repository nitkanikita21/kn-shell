package dev.knshell.uikit.components.feedback

import androidx.compose.runtime.Composable
import dev.knshell.compose.Box
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.clipOverflow
import dev.knshell.compose.height
import dev.knshell.compose.hExpand
import dev.knshell.compose.minWidth
import dev.knshell.compose.semantics
import dev.knshell.compose.weight
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.colorSet
import dev.knshell.uikit.core.uFill
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** Slots of [UMeter] an application can restyle. */
data class UMeterUi(
    /** The track. */
    val base: Modifier = Modifier,
    /** The filled part of the track. */
    val fill: Modifier = Modifier,
)

data class UMeterDefaults(
    val color: UColor = UColor.Primary,
    val size: USize = USize.Md,
    val ui: UMeterUi = UMeterUi(),
) : UComponentDefaults

/** The meter defaults of the current theme. */
@Composable
fun uMeterDefaults(): UMeterDefaults = UTheme.config.find() ?: UMeterDefaults()

/** Width of a track that is not given one. */
private const val MIN_TRACK_WIDTH = 200

/** Thickness of the track, in pixels. Same scale as [UProgress]. */
private fun USize.trackHeight(): Int = when (this) {
    USize.Xs -> 4
    USize.Sm -> 6
    USize.Md -> 8
    USize.Lg -> 10
    USize.Xl -> 12
}

/**
 * A level within a known range, such as memory in use or a temperature. It is not progress: a meter
 * does not finish. [value] is clamped to [min]..[max] and fills that share of the track, drawn as
 * [UProgress] draws its bar. From [high] up the fill is [UColor.Warning], from [critical] up
 * [UColor.Error]; below both it is [color].
 *
 * [accessibleLabel] names the meter. [valueText], when given, is what a screen reader says for the
 * value in place of the bare number.
 */
@Composable
fun UMeter(
    value: Float,
    modifier: Modifier = Modifier,
    min: Float = 0f,
    max: Float = 1f,
    high: Float? = null,
    critical: Float? = null,
    color: UColor = uMeterDefaults().color,
    size: USize = uMeterDefaults().size,
    accessibleLabel: String? = null,
    valueText: String? = null,
    ui: UMeterUi = UMeterUi(),
) {
    require(max > min) { "a UMeter needs a max above its min" }
    val tokens = UTheme.tokens
    val themed = uMeterDefaults().ui
    val trackHeight = size.trackHeight()
    val level = value.coerceIn(min, max)
    val fraction = (level - min) / (max - min)
    val fillColor = when {
        critical != null && level >= critical -> UColor.Error
        high != null && level >= high -> UColor.Warning
        else -> color
    }
    val fillModifier = Modifier.uFill(tokens.colors.colorSet(fillColor).fill).then(themed.fill).then(ui.fill)

    val reading = Semantics(
        role = Role.Meter,
        label = accessibleLabel,
        valueNow = level.toDouble(),
        valueMin = min.toDouble(),
        valueMax = max.toDouble(),
        valueText = valueText,
    )

    Row(
        modifier = Modifier
            .minWidth(MIN_TRACK_WIDTH)
            .hExpand()
            .height(trackHeight)
            .uFill(tokens.colors.secondary, radius = trackHeight / 2)
            .clipOverflow()
            .semantics(reading)
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) {
        if (fraction > 0f) Box(Modifier.weight(fraction.toDouble()).then(fillModifier))
        if (fraction < 1f) Box(Modifier.weight((1f - fraction).toDouble()))
    }
}
