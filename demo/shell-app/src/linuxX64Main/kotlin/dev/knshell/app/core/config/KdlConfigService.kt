package dev.knshell.app.core.config

import dev.knshell.core.ConfigEvent
import dev.knshell.core.ConfigListener
import dev.knshell.core.loadConfig
import dev.knshell.core.watchConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * The shell's configuration read from the KDL files at [paths], reloaded on every change. The files are
 * layers, the later over the earlier (`config.kdl`, then `settings.kdl`); rust-core merges them.
 *
 * A broken file keeps the last valid configuration and sets [problem]; missing files mean the defaults,
 * and a file that exists but cannot be read is reported as a problem, not as missing.
 */
class KdlConfigService(val paths: List<String>) : ConfigService {

    // Strict, like the defaults: an unknown key in the tree is a bug of rust-core, not of the file.
    private val json = Json

    private val _config = MutableStateFlow(defaultShellConfig())
    override val config: StateFlow<ShellConfig> = _config.asStateFlow()

    private val _problem = MutableStateFlow<String?>(null)
    override val problem: StateFlow<String?> = _problem.asStateFlow()

    // Only touched from start(), which runs on the main thread.
    private var started = false

    /**
     * Loads the file synchronously, so the first windows already follow it, then watches it.
     * The watcher reports the current state first, so the same state arrives twice at startup;
     * [apply] drops the second one because nothing changed. Idempotent.
     */
    fun start() {
        if (started) return
        started = true

        apply(loadConfig(paths))

        watchConfig(paths, object : ConfigListener {
            // Called from the Rust watcher thread.
            override fun onConfig(event: ConfigEvent) = apply(event)
        })
    }

    /**
     * Applies one result from rust-core: a new valid config, or keeps the old one and records the problem.
     * Does nothing when neither the config nor the problem changes, so a repeated state is not logged twice.
     *
     * Thread safety without a lock: the read-compare-write below is not atomic, but it is never run
     * concurrently. [start] calls it synchronously, and only then calls `watchConfig`, which spawns the
     * single watcher thread that calls it from then on; the thread spawn orders the two, so the calls
     * never overlap. If the watcher ever gets a second thread, switch to a single `MutableStateFlow` of
     * (config, problem) updated with `update {}`.
     */
    internal fun apply(event: ConfigEvent) {
        val current = _config.value
        val (next, problem) = when (event) {
            is ConfigEvent.Loaded -> when (val result = decodeTree(event.tree)) {
                is ConfigResult.Ok -> result.config to null
                is ConfigResult.Invalid -> current to result.message
            }
            is ConfigEvent.Missing -> defaultShellConfig() to null
            is ConfigEvent.Failed -> current to event.message
        }
        if (next == current && problem == _problem.value) return

        _config.value = next
        _problem.value = problem
        when {
            problem != null -> println("[config] $problem (keeping the last valid config)")
            event is ConfigEvent.Missing -> println("[config] ${paths.joinToString()} not found, using the defaults")
            else -> println("[config] applied: ${next.bars.size} bar(s)")
        }
    }

    private fun decodeTree(tree: String): ConfigResult = try {
        decodeConfig(json.decodeFromString<KdlTree>(tree))
    } catch (e: SerializationException) {
        ConfigResult.Invalid("${paths.first()}: ${e.message}")
    }
}
