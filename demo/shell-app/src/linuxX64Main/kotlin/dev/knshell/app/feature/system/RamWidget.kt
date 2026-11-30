package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.services.MemoryService
import dev.knshell.services.ShellService
import kotlinx.serialization.KSerializer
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
