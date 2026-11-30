package dev.knshell.app.core.commands

import dev.knshell.app.core.services.ServiceUsage
import dev.knshell.services.RustService
import dev.knshell.services.ShellService
import dev.knshell.shell.ShellScope

/** The `shell` namespace: commands about the process itself. */
class ShellCommands(
    private val shell: ShellScope,
    private val usage: ServiceUsage,
    private val services: List<ShellService>,
) : CommandProvider {
    override val namespace: String = "shell"
    override val commands: List<CommandSpec> = listOf(
        CommandSpec(name = "quit", help = "Stop the shell") { args ->
            args.expect(0..0, "shell quit") ?: run {
                // Called directly, not via withContext on the GTK context: the IPC handler runs on an IO
                // thread, and g_main_loop_quit is thread-safe (GLib documents it as callable from any
                // thread). It only flags the loop, so this returns at once and the reply is still written:
                // main stops the IPC server after Shell.run returns, and that waits for this handler.
                shell.quit()
                CommandResult.Ok("bye")
            }
        },
        CommandSpec(name = "services", help = "List the services, whether they run and how many widgets use them") { args ->
            args.expect(0..0, "shell services") ?: CommandResult.Ok(servicesReport())
        },
    )

    private fun servicesReport(): String {
        val users = usage.users.value
        val rows = services.map { service ->
            val running = (service as? RustService)?.isRunning ?: false
            Triple(service::class.simpleName ?: "?", if (running) "running" else "stopped", users[service] ?: 0)
        }.sortedBy { it.first }
        val width = rows.maxOfOrNull { it.first.length } ?: 0
        return rows.joinToString("\n") { (name, state, count) -> "${name.padEnd(width)}  ${state.padEnd(7)}  $count" }
    }
}
