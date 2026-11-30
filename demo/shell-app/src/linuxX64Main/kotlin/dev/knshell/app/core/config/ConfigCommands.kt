package dev.knshell.app.core.config

import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.core.commands.CommandResult
import dev.knshell.app.core.commands.CommandSpec
import dev.knshell.app.core.commands.expect

/** The `config` namespace: where the config files are and whether they are valid. */
class ConfigCommands(
    private val paths: List<String>,
    private val config: ConfigService,
    private val settings: SettingsStore,
) : CommandProvider {
    override val namespace: String = "config"
    override val commands: List<CommandSpec> = listOf(
        CommandSpec(name = "path", help = "Print the paths of the config files, the later over the earlier") { args ->
            args.expect(0..0, "config path") ?: CommandResult.Ok(paths.joinToString("\n"))
        },
        CommandSpec(name = "problem", help = "Print what is wrong with the config file, or \"ok\"") { args ->
            args.expect(0..0, "config problem") ?: CommandResult.Ok(config.problem.value ?: "ok")
        },
        CommandSpec(
            name = "set",
            usage = "<node[:arg]> <key> <value>",
            help = "Write a setting to settings.kdl, e.g. config set bar:main position bottom",
        ) { args ->
            args.expect(3..3, "config set <node[:arg]> <key> <value>") ?: edit(args[0]) { target ->
                settings.set(target, args[1], SettingsStore.parseValue(args[2]))
            }
        },
        CommandSpec(
            name = "unset",
            usage = "<node[:arg]> [key]",
            help = "Remove a setting, or a whole node, from settings.kdl",
        ) { args ->
            args.expect(1..2, "config unset <node[:arg]> [key]") ?: edit(args[0]) { target ->
                settings.unset(target, args.getOrNull(1))
            }
        },
    )

    private fun edit(target: String, change: (SettingTarget) -> Result<Unit>): CommandResult {
        val parsed = try {
            SettingTarget.parse(target)
        } catch (e: IllegalArgumentException) {
            return CommandResult.Error(e.message ?: "bad node")
        }
        return change(parsed).fold(
            onSuccess = { CommandResult.Ok() },
            onFailure = { CommandResult.Error(it.message ?: "cannot write ${settings.path}") },
        )
    }
}
