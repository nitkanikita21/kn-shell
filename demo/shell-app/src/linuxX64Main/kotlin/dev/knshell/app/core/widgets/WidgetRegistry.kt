package dev.knshell.app.core.widgets

import androidx.compose.runtime.Composable
import dev.knshell.app.core.config.WidgetEntry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * The widgets the config can refer to, by id. Resolves a config entry into a typed widget with
 * decoded params, or into an [ResolvedWidget.Error] that the bar shows as a placeholder.
 *
 * [json] decodes the widget params and should be strict: an unknown key is an error, so a typo in
 * a param does not pass silently.
 */
class WidgetRegistry(factories: List<WidgetFactory<*>>, private val json: Json) {

    private val byId: Map<String, WidgetFactory<*>> = HashMap<String, WidgetFactory<*>>().also { map ->
        for (factory in factories) {
            check(map.put(factory.id, factory) == null) { "Duplicate widget id: ${factory.id}" }
        }
    }

    fun resolve(entry: WidgetEntry): ResolvedWidget {
        val factory = byId[entry.id]
            ?: return ResolvedWidget.Error(entry.id, "Unknown widget \"${entry.id}\"")
        return decode(factory, entry.params)
    }

    private fun <P : Any> decode(factory: WidgetFactory<P>, params: JsonObject): ResolvedWidget =
        try {
            ResolvedWidget.Ok(factory, json.decodeFromJsonElement(factory.params, params))
        } catch (e: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException: a malformed or mistyped param.
            ResolvedWidget.Error(factory.id, "Bad params for \"${factory.id}\": ${e.message}")
        }
}

/** The outcome of resolving one config entry. */
sealed interface ResolvedWidget {
    class Ok<P : Any>(val factory: WidgetFactory<P>, val params: P) : ResolvedWidget {
        @Composable
        fun Render() = factory.Content(params)
    }

    data class Error(val widgetId: String, val message: String) : ResolvedWidget
}
