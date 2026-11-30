package dev.knshell.app.core.commands

/** The outcome of a command: its output, or the message to show the user. */
sealed interface CommandResult {
    data class Ok(val output: String = "") : CommandResult

    data class Error(val message: String) : CommandResult
}

/**
 * One command: `<namespace> <name> <args…>`. The handler must be thread-safe: it is called from the IPC
 * threads and from the UI. Change state through StateFlows.
 */
class CommandSpec(
    val name: String,
    /** The arguments, for help: "<id>", "[id]", "<auto|dark|light>". Empty when none. */
    val usage: String = "",
    val help: String,
    val handler: suspend (args: List<String>) -> CommandResult,
)

/** A namespace of commands a feature contributes, e.g. "bar". */
interface CommandProvider {
    val namespace: String
    val commands: List<CommandSpec>
}

/**
 * Returns an [CommandResult.Error] reading `Usage: <usage>` when the number of arguments is outside [count];
 * null when it is fine. Handlers use it as `args.expect(0..1, "bar show [id]") ?: …`.
 */
fun List<String>.expect(count: IntRange, usage: String): CommandResult.Error? =
    if (size in count) null else CommandResult.Error("Usage: $usage")
