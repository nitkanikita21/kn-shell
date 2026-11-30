package dev.knshell.app.core.commands

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The commands of the shell, by namespace. Features register their [CommandProvider]s; the IPC server,
 * the CLI and the config's `on-click` all dispatch through here.
 *
 * In the app the bus starts empty and `main` registers the providers once the Koin graph is built: a
 * provider may need something that needs the bus (`BarCommands` → `BarSurfaces` → bus), so collecting
 * the providers while the bus is being created would never end.
 */
class CommandBus(providers: List<CommandProvider> = emptyList()) {

    private val registry = MutableStateFlow<Map<String, CommandProvider>>(emptyMap())

    init {
        providers.forEach(::register)
    }

    /** Adds a provider. Throws [IllegalStateException] for a namespace or a command name already in use. */
    fun register(provider: CommandProvider) {
        val duplicate = provider.commands.groupBy { it.name }.filterValues { it.size > 1 }.keys
        check(duplicate.isEmpty()) { "Duplicate command in \"${provider.namespace}\": ${duplicate.joinToString()}" }
        registry.update { current ->
            check(provider.namespace !in current) { "Duplicate command namespace \"${provider.namespace}\"" }
            current + (provider.namespace to provider)
        }
    }

    /** True when the namespace and the command name of [tokens] are registered; the arguments are not checked. */
    fun exists(tokens: List<String>): Boolean {
        if (tokens.size < 2) return false
        val provider = registry.value[tokens[0]] ?: return false
        return provider.commands.any { it.name == tokens[1] }
    }

    /** Runs the command named by [tokens]; every failure comes back as an [CommandResult.Error]. */
    suspend fun dispatch(tokens: List<String>): CommandResult {
        if (tokens.isEmpty()) return CommandResult.Error("No command. Try: help")
        if (tokens == listOf("help")) return CommandResult.Ok(help())

        val namespace = tokens[0]
        val provider = registry.value[namespace]
            ?: return CommandResult.Error("Unknown command namespace \"$namespace\". Try: help")
        val name = tokens.getOrNull(1)
        val spec = provider.commands.firstOrNull { it.name == name }
            ?: return CommandResult.Error(
                "Unknown command \"${listOfNotNull(namespace, name).joinToString(" ")}\". " +
                    "Commands of $namespace: ${provider.commands.joinToString { it.name }}",
            )
        return try {
            spec.handler(tokens.drop(2))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CommandResult.Error("$namespace ${spec.name} failed: ${e.message}")
        }
    }

    /** Tokenizes [line], then dispatches it. A line that does not tokenize is an [CommandResult.Error]. */
    suspend fun dispatch(line: String): CommandResult {
        val tokens = try {
            tokenize(line)
        } catch (e: IllegalArgumentException) {
            return CommandResult.Error(e.message ?: "Bad command line")
        }
        return dispatch(tokens)
    }

    /** Every command, sorted by namespace and name: `<ns> <name> <usage> — <help>`, one per line. */
    fun help(): String = registry.value.values
        .flatMap { provider -> provider.commands.map { provider.namespace to it } }
        .sortedWith(compareBy({ it.first }, { it.second.name }))
        .joinToString("\n") { (namespace, spec) ->
            val head = listOf(namespace, spec.name, spec.usage).filter { it.isNotEmpty() }.joinToString(" ")
            "$head — ${spec.help}"
        }
}
