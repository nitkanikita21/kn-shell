package dev.knshell.app.feature.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.app.ui.Effect
import dev.knshell.app.ui.IndicatorColor
import dev.knshell.compose.Align
import dev.knshell.compose.Modifier
import dev.knshell.compose.Semantics
import dev.knshell.compose.align
import dev.knshell.compose.semantics
import dev.knshell.services.ShellService
import dev.knshell.services.SpectrumService
import dev.knshell.services.bucketLevels
import dev.knshell.uikit.core.colorSet
import dev.knshell.uikit.theme.UTheme
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Params of the `cava` widget, the spectrum of the sound that plays.
 *
 * - [style]: `bars`, `mirror` (bars from the middle), `curve` or `wave` (the curve filled);
 * - [bars]: how many bars, or points of the curve; [barWidth], [gap] and [height] in pixels;
 * - [effect]: `none`, `gradient`, `glow` or `pulse`, from [color] to [accent].
 */
@Serializable
data class CavaParams(
    val style: SpectrumStyle = SpectrumStyle.Bars,
    val bars: Int = 12,
    @SerialName("bar-width") val barWidth: Int = 3,
    val gap: Int = 2,
    val height: Int = 16,
    val effect: Effect = Effect.Gradient,
    val color: IndicatorColor = IndicatorColor.Primary,
    val accent: IndicatorColor = IndicatorColor.Secondary,
) {
    init {
        require(bars in 1..64) { "bars is 1 to 64, got $bars" }
        require(barWidth in 1..32 && gap in 0..32 && height in 4..64) { "bar-width 1..32, gap 0..32, height 4..64" }
    }
}

class CavaWidget(private val service: SpectrumService) : WidgetFactory<CavaParams> {
    override val id: String = "cava"
    override val params: KSerializer<CavaParams> = CavaParams.serializer()
    override val services: List<ShellService> = listOf(service)

    @Composable
    override fun Content(params: CavaParams) {
        val spectrum by service.state.collectAsState()
        val levels = bucketLevels(spectrum, params.bars)
        SpectrumDrawing(
            levels = levels,
            look = spectrumLook(params.style, params.barWidth, params.gap, params.height, params.effect, params.color, params.accent),
            modifier = Modifier.align(v = Align.Center).semantics(Semantics(label = "Audio spectrum")),
        )
    }
}

/** The look of a spectrum in the colours of the theme. */
@Composable
fun spectrumLook(
    style: SpectrumStyle,
    barWidth: Int,
    gap: Int,
    height: Int,
    effect: Effect,
    color: IndicatorColor,
    accent: IndicatorColor,
): SpectrumLook {
    val colors = UTheme.tokens.colors
    return SpectrumLook(style, barWidth, gap, height, effect, colors.colorSet(color.ui).fill, colors.colorSet(accent.ui).fill)
}
