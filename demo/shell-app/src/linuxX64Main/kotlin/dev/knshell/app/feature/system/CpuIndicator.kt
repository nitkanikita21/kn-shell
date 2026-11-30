package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.icons.lucide.Lucide
import dev.knshell.services.CpuService
import dev.knshell.ui.format
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USide
import dev.knshell.uikit.core.UVariant

@Composable
fun CpuIndicator(service: CpuService) {
    val cpu by service.state.collectAsState()
    if(cpu == null) return
    UTooltip(
        text = buildString {
            cpu?.cores?.forEach { core ->
                appendLine("Core ${core.id}: ${core.usagePercent?.format(0)}%")
            }
        },
        side = USide.Bottom,

    ) { trigger ->
        UBadge(
            label = "${cpu?.usagePercent?.format(0)}%",
            leadingIcon = Lucide.Cpu,
            color = UColor.Primary,
            variant = UVariant.Subtle,
            modifier = trigger.modifier
        )
    }
}
