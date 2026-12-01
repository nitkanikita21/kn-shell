package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.app.ui.Indicator
import dev.knshell.app.ui.IndicatorColor
import dev.knshell.app.ui.IndicatorLook
import dev.knshell.app.ui.IndicatorStyle
import dev.knshell.icons.lucide.Lucide
import dev.knshell.services.CpuService
import dev.knshell.services.ShellService
import dev.knshell.ui.format
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

/** Params of the `cpu` widget: only its looks (see [IndicatorLook]). */
@Serializable
data class CpuParams(
    override val style: IndicatorStyle = IndicatorStyle.Badge,
    override val color: IndicatorColor = IndicatorColor.Primary,
    override val icon: Boolean = true,
    override val border: Boolean = false,
) : IndicatorLook

class CpuWidget(private val service: CpuService) : WidgetFactory<CpuParams> {
    override val id: String = "cpu"
    override val params: KSerializer<CpuParams> = CpuParams.serializer()
    override val services: List<ShellService> = listOf(service)

    @Composable
    override fun Content(params: CpuParams) {
        CpuIndicator(service, params)
    }
}

@Composable
fun CpuIndicator(service: CpuService, params: CpuParams) {
    val cpu by service.state.collectAsState()
    val stats = cpu ?: return
    val text = "${stats.usagePercent?.format(0)}%"
    Indicator(
        text = text,
        look = params,
        icon = Lucide.Cpu,
        accessibleLabel = "CPU $text",
        tooltip = stats.cores.joinToString("\n") { core -> "Core ${core.id}: ${core.usagePercent?.format(0)}%" },
    )
}
