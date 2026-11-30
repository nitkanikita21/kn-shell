package dev.knshell.app.core.config

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import platform.posix.getenv

/**
 * Where the config file lives: `$KN_SHELL_CONFIG` if set, else `$XDG_CONFIG_HOME/kn-shell/config.kdl`,
 * else `$HOME/.config/kn-shell/config.kdl`. An empty variable counts as unset.
 */
@OptIn(ExperimentalForeignApi::class)
fun configPath(): String {
    fun env(name: String): String? = getenv(name)?.toKString()?.takeIf { it.isNotEmpty() }

    env("KN_SHELL_CONFIG")?.let { return it }
    env("XDG_CONFIG_HOME")?.let { return "$it/kn-shell/config.kdl" }
    val home = env("HOME") ?: "."
    return "$home/.config/kn-shell/config.kdl"
}

/**
 * Where the settings the GUI writes live: `$KN_SHELL_SETTINGS` if set, else `settings.kdl` next to
 * [configPath]. The shell reads it over the config file and never writes the config file itself.
 */
@OptIn(ExperimentalForeignApi::class)
fun settingsPath(config: String = configPath()): String {
    getenv("KN_SHELL_SETTINGS")?.toKString()?.takeIf { it.isNotEmpty() }?.let { return it }
    val directory = config.substringBeforeLast('/', missingDelimiterValue = ".")
    return "$directory/settings.kdl"
}

/** The config files in the order they apply, the later over the earlier. */
fun configLayers(): List<String> {
    val config = configPath()
    return listOf(config, settingsPath(config))
}

