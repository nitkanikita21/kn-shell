package dev.knshell.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.knshell.compose.Align
import dev.knshell.compose.Color
import dev.knshell.compose.PanZoomBackground
import dev.knshell.compose.Scroll
import dev.knshell.compose.Slider
import dev.knshell.compose.align
import dev.knshell.compose.panZooms
import kotlin.test.assertFalse
import dev.knshell.compose.Box
import dev.knshell.compose.Button
import dev.knshell.compose.Column
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.PanZoom
import dev.knshell.compose.PanZoomState
import dev.knshell.compose.expand
import dev.knshell.compose.size
import dev.knshell.compose.testTag
import dev.knshell.compose.weight
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PanZoomGraphicsTest {

    @Test
    fun `the content keeps its natural size and takes none from the window`() {
        val state = PanZoomState()
        uiTest({
            Column(modifier = Modifier.expand()) {
                PanZoom(state, Modifier.weight().testTag("view")) {
                    Box(Modifier.size(1500, 900).testTag("content")) {}
                }
                Label("below", modifier = Modifier.testTag("below"))
            }
        }) {
            val window = inspector.tree().bounds
            assertEquals(window.width, node("view").bounds.width)
            assertTrue(node("view").bounds.height < window.height)
            assertEquals(1500 to 900, node("content").bounds.let { it.width to it.height })
            assertEquals(1500 to 900, state.contentWidth to state.contentHeight)
            assertEquals(window.width, state.viewportWidth)
            // The footer is still on screen: the large content asked for nothing.
            assertTrue(node("below").bounds.y < window.height)
        }
    }

    @Test
    fun `moving and zooming places the live widgets`() {
        val state = PanZoomState()
        var presses = 0
        uiTest({
            PanZoom(state, Modifier.expand()) {
                Column {
                    Button(modifier = Modifier.size(100, 40).testTag("button"), onClick = { presses++ }) {
                        Label("press")
                    }
                }
            }
        }) {
            assertEquals(0 to 0, node("button").bounds.let { it.x to it.y })

            state.moveTo(30f, 20f)
            settle()
            assertEquals(30 to 20, node("button").bounds.let { it.x to it.y })

            state.zoomTo(2f, aroundX = 30f, aroundY = 20f)
            settle()
            val zoomed = node("button").bounds
            assertEquals(30 to 20, zoomed.x to zoomed.y)
            assertTrue(abs(zoomed.width - 200) <= 1 && abs(zoomed.height - 80) <= 1, "$zoomed")
            assertTrue(inspector.screenshot(node("button").id).isNotEmpty())

            inspector.click(node("button").id)
            settle()
            assertEquals(1, presses)
        }
    }

    @Test
    fun `a scrollable area with somewhere to go keeps its scroll and a slider does not`() {
        val state = PanZoomState()
        uiTest({
            PanZoom(state, Modifier.expand()) {
                Column(modifier = Modifier.align(Align.Start)) {
                    Slider(value = 50f, modifier = Modifier.size(200, 30).testTag("slider"), onValueChange = {})
                    Scroll(modifier = Modifier.size(200, 100).testTag("long")) {
                        Box(Modifier.size(100, 400)) {}
                    }
                    Scroll(modifier = Modifier.size(200, 100).testTag("short")) {
                        Box(Modifier.size(100, 40)) {}
                    }
                }
            }
        }) {
            val node = panZooms.values.single { it.state === state }
            fun scrolls(tag: String, dx: Float = 0f, dy: Float = 1f): Boolean {
                val bounds = node(tag).bounds
                return node.scrollsUnder(bounds.x + bounds.width / 2f, bounds.y + bounds.height / 2f, dx, dy)
            }
            assertTrue(scrolls("long"))
            assertFalse(scrolls("long", dx = 1f, dy = 0f), "it only goes up and down")
            assertFalse(scrolls("short"))
            assertFalse(scrolls("slider"))
        }
    }

    @Test
    fun `the background is painted behind the content`() {
        val state = PanZoomState()
        var background by mutableStateOf<PanZoomBackground>(PanZoomBackground.None)
        uiTest({
            PanZoom(state, Modifier.expand().testTag("view"), background = background) {
                Box(Modifier.size(40, 40)) {}
            }
        }) {
            fun picture(next: PanZoomBackground): ByteArray {
                background = next
                settle()
                return inspector.screenshot(node("view").id)
            }
            val dots = picture(PanZoomBackground.Dots(Color(255, 255, 255)))
            val grain = picture(PanZoomBackground.Grain(Color(255, 255, 255, alpha = 0.5f)))
            assertFalse(dots.contentEquals(grain))

            state.moveTo(5f, 7f)
            settle()
            assertFalse(grain.contentEquals(inspector.screenshot(node("view").id)), "the grain moves along")
        }
    }

    @Test
    fun `fit shows everything`() {
        val state = PanZoomState(x = -400f, y = -400f)
        uiTest({
            PanZoom(state, Modifier.expand()) { Box(Modifier.size(1100, 300).testTag("content")) {} }
        }) {
            state.fit(margin = 25)
            settle()

            val shown = node("content").bounds
            assertEquals(25 to 25, shown.x to shown.y)
            val room = inspector.tree().bounds.width - 50
            assertTrue(abs(shown.width - room) <= 1, "$shown in $room")
        }
    }
}
