package dev.knshell.app.feature.bar

import androidx.compose.runtime.Composable
import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.config.BarConfig
import dev.knshell.app.core.config.ConfigProblemBadge
import dev.knshell.app.core.config.WidgetEntry
import dev.knshell.app.core.services.ServiceUsage
import dev.knshell.app.core.widgets.WidgetRegistry
import dev.knshell.app.core.widgets.WidgetSlot

/**
 * One bar, built from its config: each island lists the widgets the config puts there.
 * While the config file has a [problem], the end island also shows the config badge, even if the bar has no end widgets.
 */
@Composable
fun Bar(bar: BarConfig, registry: WidgetRegistry, bus: CommandBus, usage: ServiceUsage, problem: String?) {
    BarLayout(
        start = bar.start.section(registry, bus, usage),
        center = bar.center.section(registry, bus, usage),
        end = bar.end.section(registry, bus, usage, badge = problem),
    )
}

/** The content of one island, or null when the config leaves the island out. [badge] is shown after the widgets. */
private fun List<WidgetEntry>.section(
    registry: WidgetRegistry,
    bus: CommandBus,
    usage: ServiceUsage,
    badge: String? = null,
): (@Composable () -> Unit)? {
    if (isEmpty() && badge == null) return null
    return {
        forEach { WidgetSlot(registry, bus, usage, it) }
        if (badge != null) ConfigProblemBadge(badge)
    }
}
