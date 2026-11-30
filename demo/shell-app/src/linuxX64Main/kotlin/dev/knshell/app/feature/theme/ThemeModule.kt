package dev.knshell.app.feature.theme

import dev.knshell.app.core.commands.CommandProvider
import org.koin.dsl.bind
import org.koin.dsl.module

val themeModule = module {
    single<WallpaperSource> { AwwwWallpaperSource }
    single { ThemeServiceImpl(get(), get(), get(), get()) } bind ThemeService::class
    single { ThemeCommands(get()) } bind CommandProvider::class
}
