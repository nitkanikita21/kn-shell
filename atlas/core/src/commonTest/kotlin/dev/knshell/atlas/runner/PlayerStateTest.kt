package dev.knshell.atlas.runner

import dev.knshell.atlas.runner.ui.variantOf
import dev.knshell.atlas.runner.golden.FrameLayer
import dev.knshell.atlas.runner.golden.PlayFrame
import dev.knshell.atlas.runner.ui.frameLayout
import dev.knshell.inspect.NodeBounds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerStateTest {

    private val player = PlayerState()

    @Test
    fun `a script is first shown where it failed or at its start`() {
        player.show(count = 5, failed = null)
        assertEquals(0, player.moment)

        player.show(count = 5, failed = 3)
        assertEquals(3, player.moment)

        player.go(1)
        player.show(count = 5, failed = 3)
        assertEquals(1, player.moment, "a chosen moment stays")
    }

    @Test
    fun `steps stay inside the script`() {
        player.show(count = 3, failed = null)
        player.step(-1)
        assertEquals(0, player.moment)
        player.go(Int.MAX_VALUE)
        assertEquals(2, player.moment)
        player.step(1)
        assertEquals(2, player.moment)

        // A newer run with fewer moments.
        player.show(count = 2, failed = null)
        assertEquals(1, player.moment)
    }

    @Test
    fun `playing walks to the end and starts over from there`() {
        player.show(count = 3, failed = null)
        player.toggle()
        assertTrue(player.playing)
        player.advance()
        assertEquals(1, player.moment)
        player.advance()
        assertEquals(2, player.moment)
        assertFalse(player.playing)

        player.toggle()
        assertEquals(0, player.moment)
        assertTrue(player.playing)
        player.step(1)
        assertFalse(player.playing, "a step by hand stops it")

        player.show(count = 1, failed = null)
        player.toggle()
        assertFalse(player.playing)
    }

    @Test
    fun `a frame is as large as its layers and its outline together`() {
        val frame = PlayFrame(
            moment = 1,
            layers = listOf(
                FrameLayer("story.png", NodeBounds(0, 0, 200, 100)),
                // A popup above the story, reaching past its right edge.
                FrameLayer("popup.png", NodeBounds(150, -40, 100, 40)),
            ),
            target = NodeBounds(0, 10, 50, 20),
        )

        val layout = frameLayout(frame)

        assertEquals(3 to 40, layout.dx to layout.dy)
        assertEquals(253 to 140, layout.width to layout.height)
        assertEquals(0, frameLayout(PlayFrame(0, emptyList())).width)
    }

    @Test
    fun `a variant is named by what tells its case from the others of the story`() {
        assertEquals("Dark", variantOf("Dark/Menu/Open", "Menu/Open"))
        assertEquals("Dark/Primary", variantOf("Dark/Menu/Open/Primary", "Menu/Open"))
        assertEquals("", variantOf("Menu/Open", "Menu/Open"))
    }
}
