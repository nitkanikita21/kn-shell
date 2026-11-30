package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import dev.knshell.app.core.widgets.NoParams
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.services.GpuService
import kotlinx.serialization.KSerializer

class GpuWidget(private val service: GpuService) : WidgetFactory<NoParams> {
    override val id: String = "gpu"
    override val params: KSerializer<NoParams> = NoParams.serializer()

    @Composable
    override fun Content(params: NoParams) {
        GpuIndicator(service)
    }
}
