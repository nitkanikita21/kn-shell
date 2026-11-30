package dev.knshell.app.feature.workspaces

import androidx.compose.runtime.Composable
import dev.knshell.app.core.widgets.NoParams
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.services.WorkspacesService
import dev.knshell.services.ShellService
import kotlinx.serialization.KSerializer

class WorkspacesWidget(private val service: WorkspacesService) : WidgetFactory<NoParams> {
    override val id: String = "workspaces"
    override val params: KSerializer<NoParams> = NoParams.serializer()
    override val services: List<ShellService> = listOf(service)

    @Composable
    override fun Content(params: NoParams) {
        Workspaces(service)
    }
}
