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
