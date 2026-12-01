package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.app.core.format.ByteUnit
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
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USide
import dev.knshell.uikit.core.UVariant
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
    val icon: Boolean = true,
) {
    init {
        require(card == null || cards == null) { "give card or cards, not both" }
        val unknown = PLACEHOLDER.findAll(format).map { it.groupValues[1] }.filter { it !in GPU_PLACEHOLDERS }.toList()
        require(unknown.isEmpty()) {
            "unknown placeholder ${unknown.joinToString { "{$it}" }}; known: ${GPU_PLACEHOLDERS.joinToString { "{$it}" }}"
        }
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
        GpuIndicator(shown, params.format, params.icon)
    }
}

/**
 * The first card in full, the others quieter after it, each as [format] gives it; a card that sleeps
 * shows a moon in front of its text.
 */
@Composable
fun GpuIndicator(cards: List<GpuStats>, format: String, icon: Boolean) {
    val muted = UTheme.tokens.colors.mutedForeground
    val first = cards.first()
    UTooltip(text = gpuTooltip(cards), side = USide.Bottom) { trigger ->
        UBadge(
            label = formatGpu(format, first),
            leadingIcon = when {
                first.asleep -> Lucide.Moon
                icon -> Lucide.Gpu
                else -> null
            },
            color = UColor.Primary,
            variant = UVariant.Subtle,
            accessibleLabel = cards.joinToString { "${it.name}: ${if (it.asleep) "asleep" else formatGpu(format, it)}" },
            modifier = trigger.modifier,
        ) {
            for (other in cards.drop(1)) {
                Label("·", modifier = Modifier.uTextColor(muted))
                if (other.asleep) Icon(Lucide.Moon, size = 12, color = muted)
                Label(formatGpu(format, other), modifier = Modifier.uFont(11).uTextColor(muted))
            }
        }
    }
}

/** The placeholders of [GpuParams.format]. */
val GPU_PLACEHOLDERS = listOf("usage", "vram", "vram-total", "temp", "power", "freq", "name")

private val PLACEHOLDER = Regex("""\{([a-z-]+)\}""")

/** [format] with the readings of [gpu]: usage in %, video memory in GiB, °C, W, MHz. */
fun formatGpu(format: String, gpu: GpuStats): String = PLACEHOLDER.replace(format) { match ->
    when (match.groupValues[1]) {
        "usage" -> gpu.usagePercent?.format(0)
        "vram" -> gpu.memoryUsedBytes?.toUnit(ByteUnit.GiB)?.format(1)
        "vram-total" -> gpu.memoryTotalBytes?.toUnit(ByteUnit.GiB)?.format(1)
        "temp" -> gpu.temperatureCelsius?.format(0)
        "power" -> gpu.powerWatts?.format(0)
        "freq" -> gpu.frequencyMhz?.toString()
        "name" -> gpu.name
        else -> null
    } ?: "–"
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
