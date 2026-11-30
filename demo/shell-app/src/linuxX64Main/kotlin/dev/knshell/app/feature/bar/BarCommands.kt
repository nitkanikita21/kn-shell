package dev.knshell.app.feature.bar

import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.core.commands.CommandSpec
import dev.knshell.app.core.commands.expect

/** The `bar` namespace: shows and hides the bars of the config. */
class BarCommands(private val bars: BarSurfaces) : CommandProvider {
    override val namespace: String = "bar"
    override val commands: List<CommandSpec> = listOf(
        CommandSpec(name = "show", usage = "[id]", help = "Show the bar [id], or every bar") { args ->
            args.expect(0..1, "bar show [id]") ?: bars.show(args.firstOrNull())
        },
        CommandSpec(name = "hide", usage = "[id]", help = "Hide the bar [id], or every bar") { args ->
            args.expect(0..1, "bar hide [id]") ?: bars.hide(args.firstOrNull())
        },
        CommandSpec(
            name = "toggle",
            usage = "[id]",
            help = "Hide the bar [id], or every bar, if any is shown; show them otherwise",
        ) { args ->
            args.expect(0..1, "bar toggle [id]") ?: bars.toggle(args.firstOrNull())
        },
    )
}
