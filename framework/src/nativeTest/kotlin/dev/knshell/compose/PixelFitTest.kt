package dev.knshell.compose

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PixelFitTest {

    @Test
    fun `a rendering takes the room of what it was rendered from times the zoom`() {
        val once = pixelFit(width = 600, height = 120, zoom = 1, density = 2, maxWidth = 0, maxHeight = 0)
        val twice = pixelFit(600, 120, zoom = 2, density = 2, maxWidth = 0, maxHeight = 0)

        assertEquals(300 to 60, once.width to once.height)
        assertEquals(0.5f, once.unit)
        assertEquals(600 to 120, twice.width to twice.height)
    }

    @Test
    fun `room is rounded up to whole logical pixels`() {
        val fit = pixelFit(101, 7, zoom = 1, density = 2, maxWidth = 0, maxHeight = 0)

        assertEquals(51 to 4, fit.width to fit.height)
    }

    @Test
    fun `a canvas larger than its room is shrunk by the tighter side`() {
        val fit = pixelFit(1600, 800, zoom = 1, density = 2, maxWidth = 200, maxHeight = 300)

        assertEquals(200 to 100, fit.width to fit.height)
        // One that fits is left as it is.
        assertEquals(50, pixelFit(100, 40, 1, 2, maxWidth = 200, maxHeight = 300).width)
    }

    @Test
    fun `a picture covers whole pixels of the screen`() {
        // Twice rendered, on a screen of 1.25: five screen pixels for eight picture pixels.
        assertEquals(375, screenPixels(600, each = 0.625f))
        assertEquals(1, screenPixels(1, each = 0.1f))
        assertEquals(0, screenPixels(0, each = 2f))
    }

    @Test
    fun `only a whole enlargement is shown as squares`() {
        assertTrue(squared(2f))
        assertTrue(squared(4.0000005f))
        assertFalse(squared(1f))
        assertFalse(squared(2.5f))
        assertFalse(squared(0.625f))
    }
}
