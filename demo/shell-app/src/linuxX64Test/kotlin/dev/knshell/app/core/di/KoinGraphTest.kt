package dev.knshell.app.core.di

import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.feature.bar.BarSurfaces
import dev.knshell.app.feature.bar.barModule
import dev.knshell.app.feature.media.mediaModule
import dev.knshell.app.feature.system.systemModule
import dev.knshell.app.feature.theme.ThemeService
import dev.knshell.app.feature.theme.themeModule
import dev.knshell.app.feature.window.windowModule
import dev.knshell.app.feature.workspaces.workspacesModule
import org.koin.core.context.stopKoin
import org.koin.mp.KoinPlatform
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Koin graph of the app resolves as main resolves it. A cycle in it overflows the stack and kills the process. */
class KoinGraphTest {
    @Test
    fun theAppResolvesItsSingletonsAndCommands() {
        initKoin(listOf(themeModule, workspacesModule, systemModule, windowModule, mediaModule, barModule))
        try {
            val koin = KoinPlatform.getKoin()
            val bus = koin.get<CommandBus>().apply { koin.getAll<CommandProvider>().forEach(::register) }
            koin.get<ThemeService>()
            koin.get<BarSurfaces>()
            val namespaces = bus.help().lines().map { it.substringBefore(' ') }.toSet()
            assertEquals(setOf("bar", "config", "theme", "workspaces"), namespaces)
        } finally {
            stopKoin()
        }
    }
}
