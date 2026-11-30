package dev.knshell.app.core.config

import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.core.commands.CommandResult
import dev.knshell.app.core.commands.CommandSpec
import dev.knshell.app.core.commands.expect

/** The `config` namespace: where the config file is and whether it is valid. */
class ConfigCommands(private val path: String, private val config: ConfigService) : CommandProvider {
    override val namespace: String = "config"
    override val commands: List<CommandSpec> = listOf(
        CommandSpec(name = "path", help = "Print the path of the config file") { args ->
            args.expect(0..0, "config path") ?: CommandResult.Ok(path)
        },
        CommandSpec(name = "problem", help = "Print what is wrong with the config file, or \"ok\"") { args ->
            args.expect(0..0, "config problem") ?: CommandResult.Ok(config.problem.value ?: "ok")
        },
    )
}
