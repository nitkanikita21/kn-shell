package dev.knshell.app.core.surfaces

import androidx.compose.runtime.Composable
import dev.knshell.shell.BarWindowSpec
import dev.knshell.shell.ShellScope

/** Opens windows; the real one wraps the framework's ShellScope, tests use a fake. */
fun interface SurfaceHost {
    fun open(spec: BarWindowSpec, content: @Composable () -> Unit): OpenSurface
}

/** An open window, closed through [close]. */
fun interface OpenSurface {
    fun close()
}

/** The host on the framework: a layer-shell bar window per surface. */
class ShellScopeHost(private val scope: ShellScope) : SurfaceHost {
    override fun open(spec: BarWindowSpec, content: @Composable () -> Unit): OpenSurface {
        val handle = scope.barWindow(spec, content)
        return OpenSurface { handle.close() }
    }
}
