package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.icons.lucide.Lucide
import dev.knshell.services.GpuService
import dev.knshell.ui.format
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USide
import dev.knshell.uikit.core.UVariant

@Composable
fun GpuIndicator(service: GpuService) {
    val gpu by service.state.collectAsState()
    if(gpu == null) return

    UTooltip(
        text = buildString {
            gpu!!.forEach { gpu ->
                appendLine("${gpu.name}: ${gpu.usagePercent!!.format(0)}")
            }
        },
        side = USide.Bottom,

    ) { trigger ->
        UBadge(
            label = "${gpu!![0].usagePercent?.format(0)}%",
            leadingIcon = Lucide.Gpu,
            color = UColor.Primary,
            variant = UVariant.Subtle,
            modifier = trigger.modifier
        )
    }
}
