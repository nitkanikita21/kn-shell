package dev.knshell.app.core.widgets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.commands.CommandResult
import dev.knshell.app.core.commands.tokenize
import dev.knshell.app.core.config.WidgetEntry
import dev.knshell.app.core.services.ServiceUsage
import dev.knshell.app.core.services.UseServices
import dev.knshell.compose.Box
import dev.knshell.compose.Modifier
import dev.knshell.compose.onClick
import dev.knshell.compose.pointerCursor
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USide
import dev.knshell.uikit.core.UVariant
import kotlinx.coroutines.launch

/**
 * Renders one configured widget, or a red placeholder when its entry is invalid. A widget with an
 * `on-click` runs that command on click; an on-click that names no registered command is an invalid entry.
 * The services of a widget that is shown are kept running through [usage].
 */
@Composable
fun WidgetSlot(registry: WidgetRegistry, bus: CommandBus, usage: ServiceUsage, entry: WidgetEntry) {
    val resolved = remember(entry) { registry.resolve(entry) }
    if (resolved is ResolvedWidget.Ok<*>) UseServices(usage, resolved.factory.services)
    val onClick = entry.onClick
    val clickTokens = remember(onClick) { onClick?.let { validOnClick(it, bus) } }
    when {
        resolved is ResolvedWidget.Error -> Placeholder(resolved.widgetId, resolved.message)
        onClick != null && clickTokens == null -> Placeholder(entry.id, "Unknown command in on-click: $onClick")
        resolved is ResolvedWidget.Ok<*> && clickTokens != null -> Clickable(bus, clickTokens) { resolved.Render() }
        resolved is ResolvedWidget.Ok<*> -> resolved.Render()
    }
}

/** The tokens of an on-click line when it tokenizes and names a registered command; null otherwise. */
private fun validOnClick(line: String, bus: CommandBus): List<String>? = try {
    tokenize(line).takeIf(bus::exists)
} catch (e: IllegalArgumentException) {
    null
}

/** Runs [tokens] on the bus when the content is clicked. A command error is printed to the log. */
@Composable
private fun Clickable(bus: CommandBus, tokens: List<String>, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .onClick {
                scope.launch {
                    val result = bus.dispatch(tokens)
                    if (result is CommandResult.Error) println("[commands] ${result.message}")
                }
            }
            .pointerCursor(),
    ) {
        content()
    }
}

/** The red placeholder that stands in for a widget that cannot be shown; the message is in its tooltip. */
@Composable
private fun Placeholder(widgetId: String, message: String) {
    LaunchedEffect(message) { println("[widgets] $message") }
    UTooltip(text = message, side = USide.Bottom) { trigger ->
        UBadge(
            label = "⚠ $widgetId",
            color = UColor.Error,
            variant = UVariant.Subtle,
            modifier = trigger.modifier,
        )
    }
}
