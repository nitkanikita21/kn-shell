package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import dev.knshell.app.core.widgets.NoParams
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.services.CpuService
import dev.knshell.services.ShellService
import kotlinx.serialization.KSerializer

class CpuWidget(private val service: CpuService) : WidgetFactory<NoParams> {
    override val id: String = "cpu"
    override val params: KSerializer<NoParams> = NoParams.serializer()
    override val services: List<ShellService> = listOf(service)

    @Composable
    override fun Content(params: NoParams) {
        CpuIndicator(service)
    }
}
