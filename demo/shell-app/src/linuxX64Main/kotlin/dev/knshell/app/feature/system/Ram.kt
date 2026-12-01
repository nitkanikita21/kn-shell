package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.app.core.format.ByteUnit
import dev.knshell.app.core.format.toUnit
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.app.ui.Indicator
import dev.knshell.app.ui.IndicatorColor
import dev.knshell.app.ui.IndicatorLook
import dev.knshell.app.ui.IndicatorStyle
import dev.knshell.icons.lucide.Lucide
import dev.knshell.services.MemoryService
import dev.knshell.services.ShellService
import dev.knshell.ui.format
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Params of the `ram` widget: what it shows, and its looks (see [IndicatorLook]). */
@Serializable
data class RamParams(
    val display: DisplayType = DisplayType.Size,
    override val style: IndicatorStyle = IndicatorStyle.Badge,
    override val color: IndicatorColor = IndicatorColor.Primary,
    override val icon: Boolean = true,
    override val border: Boolean = false,
) : IndicatorLook

class RamWidget(private val service: MemoryService) : WidgetFactory<RamParams> {
    override val id: String = "ram"
    override val params: KSerializer<RamParams> = RamParams.serializer()
    override val services: List<ShellService> = listOf(service)

    @Composable
    override fun Content(params: RamParams) {
        RamIndicator(service, params)
    }
}

@Serializable
enum class DisplayType {
    @SerialName("size") Size,
    @SerialName("percent") Percent,
}

@Composable
fun RamIndicator(service: MemoryService, params: RamParams) {
    val memory by service.state.collectAsState()
    val used = memory?.usedBytes ?: return
    val total = memory?.totalBytes
    val text = when (params.display) {
        DisplayType.Percent -> total?.takeIf { it > 0uL }?.let { "${(used.toDouble() * 100 / it.toDouble()).toFloat().format(0)}%" } ?: "–"
        DisplayType.Size -> used.toUnit(ByteUnit.GiB).format(1) + "GiB"
    }
    Indicator(text = text, look = params, icon = Lucide.MemoryStick, accessibleLabel = "Memory $text")
}
