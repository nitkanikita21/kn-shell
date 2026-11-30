package dev.knshell.app.core.commands

import dev.knshell.shell.ShellScope

/** The `shell` namespace: commands about the process itself. */
class ShellCommands(private val shell: ShellScope) : CommandProvider {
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
    )
}
