package dev.knshell.app.feature.theme

import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.core.commands.CommandResult
import dev.knshell.app.core.commands.CommandSpec
import dev.knshell.app.core.commands.expect

/** The `theme` namespace: commands on the theme that the shell derives from the wallpaper. */
class ThemeCommands(private val theme: ThemeService) : CommandProvider {
    override val namespace: String = "theme"
    override val commands: List<CommandSpec> = listOf(
        CommandSpec(name = "reload", help = "Re-read the wallpaper and re-derive the theme") { args ->
            args.expect(0..0, "theme reload") ?: run {
                theme.reloadTheme()
                CommandResult.Ok()
            }
        },
    )
}
