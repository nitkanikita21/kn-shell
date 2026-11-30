package dev.knshell.app.feature.theme

import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.services.ShellService
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

val themeModule = module {
    single<WallpaperSource> { AwwwWallpaperSource }
    single { ThemeServiceImpl(get(), get(), get(), get()) } binds arrayOf(ThemeService::class, ShellService::class)
    single { ThemeCommands(get()) } bind CommandProvider::class
}
