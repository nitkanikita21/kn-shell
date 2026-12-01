package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.app.core.format.ByteUnit
import dev.knshell.app.core.format.toUnit
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.icons.lucide.Lucide
import dev.knshell.services.MemoryService
import dev.knshell.services.ShellService
import dev.knshell.ui.format
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UVariant
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Params of the `ram` widget, e.g. `ram display="percent"`. */
@Serializable
data class RamParams(val display: DisplayType = DisplayType.Size)

class RamWidget(private val service: MemoryService) : WidgetFactory<RamParams> {
    override val id: String = "ram"
    override val params: KSerializer<RamParams> = RamParams.serializer()
    override val services: List<ShellService> = listOf(service)

    @Composable
    override fun Content(params: RamParams) {
        RamIndicator(service, params.display)
    }
}

@Serializable
enum class DisplayType {
    @SerialName("size") Size,
    @SerialName("percent") Percent,
}

@Composable
fun RamIndicator(
    service: MemoryService,
    displayType: DisplayType = DisplayType.Size
) {
    val memory by service.state.collectAsState()
    if(memory == null) return

    val label = when(displayType) {
        DisplayType.Percent -> "${(memory!!.totalBytes!! / memory!!.usedBytes!!)} %"
        DisplayType.Size -> memory!!.usedBytes!!.toUnit(ByteUnit.GiB).format(1) + "GiB"
    }

    UBadge(
        label,
        leadingIcon = Lucide.MemoryStick,
        color = UColor.Primary,
        variant = UVariant.Subtle,
    )
}
