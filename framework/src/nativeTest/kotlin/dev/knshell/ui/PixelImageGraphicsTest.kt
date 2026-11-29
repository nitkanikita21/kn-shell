package dev.knshell.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.knshell.compose.Align
import dev.knshell.compose.Column
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.PixelImage
import dev.knshell.compose.PixelLayer
import dev.knshell.compose.align
import dev.knshell.compose.testTag
import kotlin.test.Test
import kotlin.test.assertEquals

class PixelImageGraphicsTest {

    @Test
    fun `it takes the room of what was rendered times the zoom or what it is shrunk to`() {
        var zoom by mutableStateOf(1)
        var limit by mutableStateOf(0)
        uiTest({
            Column(modifier = Modifier.align(Align.Start)) {
                PixelImage(
                    // A file that is not there leaves its place empty and takes the room all the same.
                    listOf(PixelLayer("/nonexistent.png", 5, 5)),
                    width = 240,
                    height = 60,
                    modifier = Modifier.align(Align.Start).testTag("picture"),
                    density = 2,
                    zoom = zoom,
                    maxWidth = limit,
                )
            }
        }) {
            fun size() = node("picture").bounds.let { it.width to it.height }
            assertEquals(120 to 30, size())
            zoom = 4
            settle()
            assertEquals(480 to 120, size())
            limit = 60
            settle()
            assertEquals(60 to 15, size())
        }
    }

    @Test
    fun `a screenshot can be taken finer than the window draws`() {
        uiTest({
            Column(modifier = Modifier.align(Align.Start)) {
                Label("text", modifier = Modifier.align(Align.Start).testTag("label"))
            }
        }) {
            val label = node("label")
            val own = inspector.screenshot(label.id)
            val finer = inspector.screenshot(label.id, scale = 2)

            fun side(png: ByteArray, at: Int) = (0 until 4).fold(0) { all, i -> all * 256 + (png[at + i].toInt() and 0xFF) }
            // The size in the header of a PNG.
            assertEquals(label.bounds.width to label.bounds.height, side(own, 16) to side(own, 20))
            assertEquals(2 * label.bounds.width to 2 * label.bounds.height, side(finer, 16) to side(finer, 20))
        }
    }
}
