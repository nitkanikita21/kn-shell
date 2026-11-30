@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package dev.knshell.app.core.ipc

import kotlinx.cinterop.toKString
import platform.posix.getenv
import platform.posix.getuid

/**
 * Where the IPC socket lives: `$KN_SHELL_SOCKET` if set, else `$XDG_RUNTIME_DIR/kn-shell.sock`,
 * else `/tmp/kn-shell-<uid>.sock`. An empty variable counts as unset.
 */
fun ipcSocketPath(): String {
    fun env(name: String): String? = getenv(name)?.toKString()?.takeIf { it.isNotEmpty() }

    env("KN_SHELL_SOCKET")?.let { return it }
    env("XDG_RUNTIME_DIR")?.let { return "$it/kn-shell.sock" }
    return "/tmp/kn-shell-${getuid()}.sock"
}
