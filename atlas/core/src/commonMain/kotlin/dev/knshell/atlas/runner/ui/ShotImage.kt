// ---------------------------------------------------------------------------
// Rendered pictures on screen. Every one the atlas shows goes through here.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import dev.knshell.atlas.runner.golden.GoldenController
import dev.knshell.compose.Modifier
import dev.knshell.compose.PixelImage
import dev.knshell.compose.PixelLayer

/**
 * The rendering at [path], [width]×[height] pixels with [density] of them for each logical pixel of
 * its story: shown at the story's size, [zoom] times that, or shrunk to [maxWidth] or [maxHeight].
 */
@Composable
internal fun ShotImage(
    golden: GoldenController,
    path: String,
    width: Int,
    height: Int,
    density: Int,
    modifier: Modifier = Modifier,
    zoom: Int = 1,
    maxWidth: Int = 0,
    maxHeight: Int = 0,
) {
    // The same path holds other pixels after another run, and a picture reads its file once.
    key(golden.generation, path) {
        PixelImage(
            listOf(PixelLayer(path)),
            width,
            height,
            modifier = modifier,
            density = density,
            zoom = zoom,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
        )
    }
}
