package dev.knshell.app.feature.bar

import dev.knshell.app.core.commands.CommandProvider
import org.koin.dsl.bind
import org.koin.dsl.module

val barModule = module {
    single { BarSurfaces(get(), get(), get()) }
    single { BarCommands(get()) } bind CommandProvider::class
}
