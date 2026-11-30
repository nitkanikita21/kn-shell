package dev.knshell.app.feature.workspaces

import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.core.widgets.WidgetFactory
import org.koin.dsl.bind
import org.koin.dsl.module

val workspacesModule = module {
    single { WorkspacesWidget(get()) } bind WidgetFactory::class
    single { WorkspacesCommands(get()) } bind CommandProvider::class
}
