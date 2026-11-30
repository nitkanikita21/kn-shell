package dev.knshell.app.core.widgets

import androidx.compose.runtime.Composable
import dev.knshell.services.ShellService
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

/** A widget the config can place in a bar. Features bind their factories in Koin. */
interface WidgetFactory<P : Any> {
    /** The id the config refers to, e.g. "cpu". Unique among the registered factories. */
    val id: String

    /** Decodes the params from the config; @Serializable defaults fill in what the config leaves out. */
    val params: KSerializer<P>

    /** The services the widget reads. They run while at least one widget that needs them is shown. */
    val services: List<ShellService> get() = emptyList()

    @Composable
    fun Content(params: P)
}

/** Params of a widget that takes none. */
@Serializable
data object NoParams
