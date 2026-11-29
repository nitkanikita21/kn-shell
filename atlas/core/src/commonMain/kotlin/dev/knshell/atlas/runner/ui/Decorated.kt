package dev.knshell.atlas.runner.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import dev.knshell.atlas.core.AtlasControls
import dev.knshell.atlas.core.arg.ArgValues
import dev.knshell.compose.Modifier
import dev.knshell.compose.OverlayHost
import dev.knshell.compose.StyleReset

/** The controls of the catalog with the values to apply: the ones of the panel, or of a golden set. */
internal class Surroundings(val controls: AtlasControls, val values: ArgValues)

/** What surrounds the stories of the preview; `null` when the catalog describes no controls. */
internal val LocalSurroundings = compositionLocalOf<Surroundings?> { null }

/**
 * Everything that surrounds a story, the same in the preview and in the golden run: styles of the
 * surroundings stop here, then the catalog's own wrapping is applied.
 */
@Composable
internal fun Decorated(surroundings: Surroundings?, modifier: Modifier, story: @Composable () -> Unit) {
    StyleReset(modifier) {
        // Room for the story's dialogs and toasts.
        OverlayHost {
            if (surroundings == null) {
                story()
            } else {
                // Not keyed by the values: a story keeps its state while a control is moved.
                surroundings.controls.surround(surroundings.values, story)
            }
        }
    }
}
