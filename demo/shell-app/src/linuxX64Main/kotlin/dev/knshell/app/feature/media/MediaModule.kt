package dev.knshell.app.feature.media

import dev.knshell.app.core.widgets.WidgetFactory
import org.koin.dsl.bind
import org.koin.dsl.module

val mediaModule = module {
    single { CavaWidget(get()) } bind WidgetFactory::class
    single { MediaWidget(get(), get()) } bind WidgetFactory::class
}
