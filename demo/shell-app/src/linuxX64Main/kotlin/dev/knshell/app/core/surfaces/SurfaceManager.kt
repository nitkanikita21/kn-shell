package dev.knshell.app.core.surfaces

import androidx.compose.runtime.Composable
import dev.knshell.shell.BarWindowSpec

/**
 * Keeps the open windows in line with what the features want: each feature reconciles its own surfaces,
 * and the manager opens, closes and reopens windows through the [host].
 */
class SurfaceManager(
    private val host: SurfaceHost,
    /** Wraps the content of every surface, e.g. in the shell's theme. */
    private val wrap: @Composable (content: @Composable () -> Unit) -> Unit = { it() },
) {
    private val openSurfaces = mutableMapOf<SurfaceKey, Pair<BarWindowSpec, OpenSurface>>()

    /**
     * Makes the open surfaces of [owner] match [requests]:
     * a new key → open; a key no longer requested → close; the same key with a different window spec → close and reopen;
     * the same key and spec → nothing (its content follows the config by itself, so the window is kept).
     * Surfaces of other owners are not touched. Call on the GTK main thread.
     */
    fun reconcile(owner: String, requests: List<SurfaceRequest>) {
        require(requests.all { it.key.owner == owner }) {
            "reconcile(\"$owner\") got surfaces of other owners: ${requests.map { it.key }.filter { it.owner != owner }}"
        }
        val wanted = LinkedHashMap<SurfaceKey, SurfaceRequest>()
        for (request in requests) {
            require(wanted.put(request.key, request) == null) { "Duplicate surface key: ${request.key}" }
        }

        // Close first, so a reopened surface never coexists with its old window.
        val owned = openSurfaces.keys.filter { it.owner == owner }
        for (key in owned) {
            val (spec, surface) = openSurfaces.getValue(key)
            val request = wanted[key]
            when {
                request == null -> {
                    println("[surfaces] close $key")
                    surface.close()
                    openSurfaces.remove(key)
                }
                request.window != spec -> {
                    println("[surfaces] reopen $key (window spec changed)")
                    surface.close()
                    openSurfaces.remove(key)
                }
            }
        }

        for ((key, request) in wanted) {
            if (key in openSurfaces) continue
            println("[surfaces] open $key")
            val surface = host.open(request.window) { wrap(request.content) }
            openSurfaces[key] = request.window to surface
        }
    }
}
