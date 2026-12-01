package dev.knshell.app.feature.system

import dev.knshell.app.core.widgets.WidgetFactory
import org.koin.dsl.bind
import org.koin.dsl.module

val systemModule = module {
    single { CpuWidget(get()) } bind WidgetFactory::class
    single { NetworkWidget(get()) } bind WidgetFactory::class
    single { CpuWidget(get()) } bind WidgetFactory::class
    single { GpuWidget(get()) } bind WidgetFactory::class
    single { RamWidget(get()) } bind WidgetFactory::class
}
