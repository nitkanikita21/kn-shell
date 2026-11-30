package dev.knshell.app.core.di

import dev.knshell.app.core.AppScope
import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.core.config.ConfigCommands
import dev.knshell.app.core.config.ConfigService
import dev.knshell.app.core.config.KdlConfigService
import dev.knshell.app.core.config.SettingsStore
import dev.knshell.app.core.config.configLayers
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.app.core.widgets.WidgetRegistry
import kotlinx.serialization.json.Json
import org.koin.dsl.bind
import org.koin.dsl.module

/** The core's own singletons. Features contribute their widgets through their own modules. */
val coreModule = module {
    // Lenient: used by the services that decode external JSON (palette, awww).
    single { Json { ignoreUnknownKeys = true } }
    single { AppScope() }
    single { KdlConfigService(configLayers()) } bind ConfigService::class
    single { SettingsStore(get<KdlConfigService>().paths.last()) }
    single { ConfigCommands(get<KdlConfigService>().paths, get(), get()) } bind CommandProvider::class
    // Empty: main registers getAll<CommandProvider>() into it (see CommandBus on why not here).
    single { CommandBus() }
    // Strict, on purpose: a typo in a widget's params is an error, not a silently ignored key.
    // Kept out of the Koin container so `get<Json>()` still returns the lenient instance.
    single { WidgetRegistry(getAll<WidgetFactory<*>>(), Json) }
}
