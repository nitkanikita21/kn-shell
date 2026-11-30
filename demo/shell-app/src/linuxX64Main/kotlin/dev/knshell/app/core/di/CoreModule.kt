package dev.knshell.app.core.di

import dev.knshell.app.core.AppScope
import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.core.config.ConfigCommands
import dev.knshell.app.core.config.ConfigService
import dev.knshell.app.core.config.KdlConfigService
import dev.knshell.app.core.config.configPath
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.app.core.widgets.WidgetRegistry
import dev.knshell.services.ShellService
import kotlinx.serialization.json.Json
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

/** The core's own singletons. Features contribute their widgets through their own modules. */
val coreModule = module {
    // Lenient: used by the services that decode external JSON (palette, awww).
    single { Json { ignoreUnknownKeys = true } }
    single { AppScope() }
    single { KdlConfigService(configPath()) } binds arrayOf(ConfigService::class, ShellService::class)
    single { ConfigCommands(get<KdlConfigService>().path, get()) } bind CommandProvider::class
    // Created on first use, after initKoin has loaded the feature modules, so it collects every provider.
    single { CommandBus(getAll<CommandProvider>()) }
    // Strict, on purpose: a typo in a widget's params is an error, not a silently ignored key.
    // Kept out of the Koin container so `get<Json>()` still returns the lenient instance.
    single { WidgetRegistry(getAll<WidgetFactory<*>>(), Json) }
}
