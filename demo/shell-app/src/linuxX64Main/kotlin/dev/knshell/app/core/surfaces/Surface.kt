package dev.knshell.app.core.surfaces

import androidx.compose.runtime.Composable
import dev.knshell.shell.BarWindowSpec

/** Where a surface lives: the feature that owns it, its id within that feature, and its monitor (null = the default one; several monitors come later). */
data class SurfaceKey(val owner: String, val id: String, val output: String? = null)

/** A surface a feature wants open: the window it needs and what to show in it. */
class SurfaceRequest(val key: SurfaceKey, val window: BarWindowSpec, val content: @Composable () -> Unit)
