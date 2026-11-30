package dev.knshell.app.feature.bar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.commands.CommandResult
import dev.knshell.app.core.config.ConfigService
import dev.knshell.app.core.config.ShellConfig
import dev.knshell.app.core.services.ServiceUsage
import dev.knshell.app.core.surfaces.SurfaceKey
import dev.knshell.app.core.surfaces.SurfaceManager
import dev.knshell.app.core.surfaces.SurfaceRequest
import dev.knshell.app.core.widgets.WidgetRegistry
import dev.knshell.shell.Monitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Keeps one bar surface open per bar of the config, except the bars that are hidden. */
class BarSurfaces(
    private val config: ConfigService,
    private val registry: WidgetRegistry,
    private val bus: CommandBus,
) {
    /** The ids of the bars that are hidden. An id that is no longer in the config is simply ignored. */
    private val hidden = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Reconciles now and on every config or visibility change, in [scope] (the GTK main-thread scope).
     * A bar is opened on each of the [monitors] its `output` names, and follows them as they come and go.
     * The widgets of the bars use their services through [usage].
     */
    fun attach(
        surfaces: SurfaceManager,
        monitors: StateFlow<List<Monitor>>,
        usage: ServiceUsage,
        scope: CoroutineScope,
    ): Job = scope.launch {
        combine(config.config, hidden, monitors) { cfg, hiddenIds, screens ->
            requests(cfg, hiddenIds, screens.map { it.connector }, usage)
        }
            .collect { surfaces.reconcile(OWNER, it) }
    }

    /** Shows the bar [id], or every bar when [id] is null. */
    fun show(id: String?): CommandResult {
        val targets = targets(id) ?: return unknownBar(id)
        hidden.update { it - targets.toSet() }
        return CommandResult.Ok()
    }

    /** Hides the bar [id], or every bar when [id] is null. */
    fun hide(id: String?): CommandResult {
        val targets = targets(id) ?: return unknownBar(id)
        hidden.update { it + targets }
        return CommandResult.Ok()
    }

    /** Hides the targets if any of them is shown, otherwise shows them all. */
    fun toggle(id: String?): CommandResult {
        val targets = targets(id) ?: return unknownBar(id)
        val anyShown = targets.any { it !in hidden.value }
        hidden.update { if (anyShown) it + targets else it - targets.toSet() }
        return CommandResult.Ok()
    }

    /** The bar ids a command applies to: the one named, or all of the config's bars; null for an unknown id. */
    private fun targets(id: String?): List<String>? {
        val ids = config.config.value.bars.map { it.id }
        if (id == null) return ids
        return if (id in ids) listOf(id) else null
    }

    private fun unknownBar(id: String?): CommandResult.Error {
        val known = config.config.value.bars.joinToString { it.id }.ifEmpty { "none" }
        return CommandResult.Error("Unknown bar \"$id\". Bars of the config: $known")
    }

    private fun requests(
        cfg: ShellConfig,
        hiddenIds: Set<String>,
        connectors: List<String>,
        usage: ServiceUsage,
    ): List<SurfaceRequest> =
        cfg.bars.filter { it.id !in hiddenIds }.flatMap { bar ->
            bar.output.resolve(connectors).map { output ->
                SurfaceRequest(SurfaceKey(OWNER, bar.id, output), bar.toWindowSpec().copy(output = output)) {
                    BarContent(bar.id, usage)
                }
            }
        }

    /** The bar's content reads its own entry live, so a widget change recomposes without reopening the window. */
    @Composable private fun BarContent(id: String, usage: ServiceUsage) {
        val cfg by config.config.collectAsState()
        val problem by config.problem.collectAsState()
        val bar = cfg.bars.firstOrNull { it.id == id }
        if (bar != null) Bar(bar, registry, bus, usage, problem)
    }

    private companion object { const val OWNER = "bar" }
}
