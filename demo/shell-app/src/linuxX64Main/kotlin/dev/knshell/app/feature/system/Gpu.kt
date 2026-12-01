package dev.knshell.app.feature.system

import dev.knshell.app.ui.IndicatorStyle
import dev.knshell.app.ui.IndicatorLook
import dev.knshell.app.ui.IndicatorColor
import dev.knshell.app.ui.Indicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.app.core.format.ByteUnit
import dev.knshell.app.core.format.fillPlaceholders
import dev.knshell.app.core.format.requireKnownPlaceholders
import dev.knshell.app.core.format.toUnit
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.compose.Icon
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.core.GpuPowerState
import dev.knshell.core.GpuStats
import dev.knshell.core.GpuVendor
import dev.knshell.icons.lucide.Lucide
import dev.knshell.services.GpuService
import dev.knshell.services.ShellService
import dev.knshell.ui.format
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.theme.UTheme
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

/**
 * Params of the `gpu` widget.
 *
 * - [card]: the PCI address of the one card to show (`gpu card="0000:01:00.0"`);
 * - [cards]: several addresses, separated by spaces, in one badge; the first is shown in full, the
 *   others quieter after it;
 * - neither: every card, the one with the most video memory of its own first.
 *
 * [format] is the text of each card, with the placeholders of [GPU_PLACEHOLDERS]; a value the card
 * does not report shows as `–`. [icon] shows the GPU icon in front. The addresses are in the tooltip.
 */
@Serializable
data class GpuParams(
    val card: String? = null,
    val cards: String? = null,
    val format: String = "{usage}%",
    override val style: IndicatorStyle = IndicatorStyle.Badge,
    override val color: IndicatorColor = IndicatorColor.Primary,
    override val icon: Boolean = true,
    override val border: Boolean = false,
) : IndicatorLook {
    init {
        require(card == null || cards == null) { "give card or cards, not both" }
        requireKnownPlaceholders(format, GPU_PLACEHOLDERS)
    }

    /** The cards to show, in their order; addresses the machine does not have are left out. */
    fun select(all: List<GpuStats>): List<GpuStats> {
        val ids = card?.let(::listOf) ?: cards?.split(' ')?.filter { it.isNotEmpty() }
        return ids?.mapNotNull { id -> all.firstOrNull { it.id == id } }
            ?: all.sortedByDescending { if (it.vendor == GpuVendor.INTEL) 0uL else it.memoryTotalBytes ?: 0uL }
    }
}

class GpuWidget(private val service: GpuService) : WidgetFactory<GpuParams> {
    override val id: String = "gpu"
    override val params: KSerializer<GpuParams> = GpuParams.serializer()
    override val services: List<ShellService> = listOf(service)

    @Composable
    override fun Content(params: GpuParams) {
        val gpus by service.state.collectAsState()
        val shown = params.select(gpus.orEmpty())
        if (shown.isEmpty()) return
        GpuIndicator(shown, params)
    }
}

/**
 * The first card in full, the others quieter after it, each as the format gives it; a card that sleeps
 * shows a moon in front of its text.
 */
@Composable
fun GpuIndicator(cards: List<GpuStats>, params: GpuParams) {
    val muted = UTheme.tokens.colors.mutedForeground
    val first = cards.first()
    Indicator(
        text = formatGpu(params.format, first),
        look = params,
        icon = if (first.asleep) Lucide.Moon else Lucide.Gpu,
        accessibleLabel = cards.joinToString { "${it.name}: ${if (it.asleep) "asleep" else formatGpu(params.format, it)}" },
        tooltip = gpuTooltip(cards),
    ) {
        for (other in cards.drop(1)) {
            Label("·", modifier = Modifier.uTextColor(muted))
            if (other.asleep) Icon(Lucide.Moon, size = 12, color = muted)
            Label(formatGpu(params.format, other), modifier = Modifier.uFont(11).uTextColor(muted))
        }
    }
}

/** The placeholders of [GpuParams.format]. */
val GPU_PLACEHOLDERS = listOf("usage", "vram", "vram-total", "temp", "power", "freq", "name")

/** [format] with the readings of [gpu]: usage in %, video memory in GiB, °C, W, MHz. */
fun formatGpu(format: String, gpu: GpuStats): String = fillPlaceholders(format) { name ->
    when (name) {
        "usage" -> gpu.usagePercent?.format(0)
        "vram" -> gpu.memoryUsedBytes?.toUnit(ByteUnit.GiB)?.format(1)
        "vram-total" -> gpu.memoryTotalBytes?.toUnit(ByteUnit.GiB)?.format(1)
        "temp" -> gpu.temperatureCelsius?.format(0)
        "power" -> gpu.powerWatts?.format(0)
        "freq" -> gpu.frequencyMhz?.toString()
        "name" -> gpu.name
        else -> null
    }
}

/** One line per card: its name, its address for the config, and what it reports. */
fun gpuTooltip(cards: List<GpuStats>): String = cards.joinToString("\n \n") { gpu ->
    val readings = if (gpu.asleep) {
        "asleep"
    } else {
        listOfNotNull(
            gpu.usagePercent?.let { "${it.format(0)}%" },
            gpu.memoryUsedBytes?.let { formatGpu("{vram} / {vram-total} GiB", gpu) },
            gpu.temperatureCelsius?.let { "${it.format(0)}°C" },
        ).joinToString(" · ")
    }
    "${gpu.name} (${gpu.id}): $readings"
}

private val GpuStats.asleep: Boolean get() = state == GpuPowerState.SUSPENDED
