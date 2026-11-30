package dev.knshell.app.core.di

import dev.knshell.app.core.services.servicesModule
import org.koin.core.context.startKoin
import org.koin.core.module.Module

/**
 * Starts the application's Koin container: the core, the framework services, then the modules of
 * the features. Call this from `main` before the first composition is entered.
 *
 * One singleton per long-lived service; every feature contributes its own module. Services that
 * need others get them through their constructors (`ThemeServiceImpl(get(), get(), get())`).
 *
 * Composables do not look services up: `main.kt`, the composition root, reads the container once
 * and passes the dependencies down to the composables as parameters.
 */
fun initKoin(featureModules: List<Module>) {
    startKoin {
        modules(listOf(coreModule, servicesModule) + featureModules)
    }
}
