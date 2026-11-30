package dev.knshell.app.feature.workspaces

import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.core.commands.CommandResult
import dev.knshell.app.core.commands.CommandSpec
import dev.knshell.app.core.commands.expect
import dev.knshell.services.WorkspacesService

/** The `workspaces` namespace: commands on the compositor's workspaces. */
class WorkspacesCommands(private val service: WorkspacesService) : CommandProvider {
    override val namespace: String = "workspaces"
    override val commands: List<CommandSpec> = listOf(
        CommandSpec(name = "focus", usage = "<name>", help = "Switch to the workspace <name>") { args ->
            args.expect(1..1, "workspaces focus <name>") ?: run {
                service.focus(args[0])
                CommandResult.Ok()
            }
        },
    )
}
