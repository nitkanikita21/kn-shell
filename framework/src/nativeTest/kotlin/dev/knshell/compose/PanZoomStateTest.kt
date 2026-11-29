package dev.knshell.compose

import kotlin.test.assertNull
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PanZoomStateTest {

    private fun assertClose(expected: Float, actual: Float) = assertTrue(abs(expected - actual) < 0.01f, "$expected != $actual")

    @Test
    fun `zooming keeps what is under the point`() {
        val state = PanZoomState(x = 10f, y = 20f)
        // The content point under (110, 220) is (100, 200).
        state.zoomTo(2f, aroundX = 110f, aroundY = 220f)

        assertClose(110f, state.x + 100 * state.scale)
        assertClose(220f, state.y + 200 * state.scale)
    }

    @Test
    fun `the scale stays within its limits and the place with it`() {
        val state = PanZoomState()
        state.zoomTo(100f, aroundX = 0f, aroundY = 0f)
        assertEquals(PanZoomState.MAX_SCALE, state.scale)

        state.zoomTo(0f, aroundX = 50f, aroundY = 50f)
        assertEquals(PanZoomState.MIN_SCALE, state.scale)
        val x = state.x
        // Already at the limit: nothing moves.
        state.zoomBy(0.5f, aroundX = 300f, aroundY = 300f)
        assertEquals(x, state.x)
    }

    @Test
    fun `fit shrinks large content and does not enlarge small content`() {
        val state = PanZoomState(x = -50f)
        state.fit()
        assertEquals(-50f, state.x, "nothing is laid out yet")

        state.viewportWidth = 500
        state.viewportHeight = 400
        state.contentWidth = 900
        state.contentHeight = 100
        state.fit(margin = 25)
        assertClose(0.5f, state.scale)
        assertEquals(25f to 25f, state.x to state.y)

        state.contentWidth = 90
        state.fit(margin = 25)
        assertEquals(1f, state.scale)
    }

    @Test
    fun `a wheel scrolls by notches and a touchpad by pixels`() {
        val state = PanZoomState()
        scrollPanZoom(state, 0f, 1f, wheel = true, ctrl = false, shift = false, pointerX = 0f, pointerY = 0f)
        assertEquals(0f to -48f, state.x to state.y)

        scrollPanZoom(state, 5f, 7f, wheel = false, ctrl = false, shift = false, pointerX = 0f, pointerY = 0f)
        assertEquals(-12.5f to -65.5f, state.x to state.y)
    }

    @Test
    fun `a pinch zooms around the fingers and follows them`() {
        val state = PanZoomState()
        pinchPanZoom(state, 2f, centerX = 100f, centerY = 60f, movedX = 0f, movedY = 0f)
        assertEquals(2f, state.scale)
        assertEquals(-100f to -60f, state.x to state.y)

        pinchPanZoom(state, 2f, centerX = 110f, centerY = 60f, movedX = 10f, movedY = 0f)
        assertEquals(-90f to -60f, state.x to state.y)
    }

    @Test
    fun `a swipe runs on and slows down until it stops`() {
        val state = PanZoomState()
        state.fling(1f, -0.5f)
        state.glideFor(100f)
        val first = state.x
        assertTrue(first > 50f && first < 100f, "$first")
        assertClose(-first / 2, state.y)

        state.glideFor(100f)
        assertTrue(state.x - first < first, "the second tenth of a second is shorter")

        repeat(100) { state.glideFor(100f) }
        assertNull(state.glide)
        // All of the way: the speed times the time it takes to slow to 1/e of it.
        assertTrue(abs(state.x - 250f) < 10f, "${state.x}")
    }

    @Test
    fun `a flick goes on the way the swipe went and at its speed`() {
        val state = PanZoomState()
        // Fingers going down the touchpad: positive deltas, and a positive speed from GTK.
        scrollPanZoom(state, 0f, 10f, wheel = false, ctrl = false, shift = false, pointerX = 0f, pointerY = 0f)
        // 400 units a second are 1 pixel of the view a millisecond.
        val (x, y) = flingVelocity(0f, 400f, stillFor = 5_000)

        assertTrue(state.y < 0f && y < 0f, "the view went ${state.y} and goes on $y")
        assertClose(-1f, y)
        assertClose(0f, x)
    }

    @Test
    fun `a gentle or rested lift does not move the view and a wild one is held back`() {
        assertEquals(0f to 0f, flingVelocity(0f, 100f, stillFor = 5_000), "gentle")
        assertEquals(0f to 0f, flingVelocity(0f, 2000f, stillFor = 200_000), "rested")

        val (x, y) = flingVelocity(-30_000f, 40_000f, stillFor = 5_000)
        assertClose(2.4f, x)
        assertClose(-3.2f, y)
        val state = PanZoomState()
        state.fling(x, y)
        repeat(100) { state.glideFor(100f) }
        assertTrue(hypot(state.x, state.y) <= 1000f, "${state.x}, ${state.y}")
    }

    @Test
    fun `any other move ends a swipe and a slow lift starts none`() {
        val state = PanZoomState()
        state.fling(1f, 0f)
        state.panBy(5f, 0f)
        assertNull(state.glide)
        state.fling(1f, 0f)
        state.zoomTo(2f)
        assertNull(state.glide)

        state.fling(0.01f, 0f)
        assertNull(state.glide)
    }

    @Test
    fun `dots thin out when they would run together`() {
        assertEquals(24f, dotCell(24, 1f))
        assertEquals(48f, dotCell(24, 2f))
        assertEquals(19.2f, dotCell(24, 0.1f) * 1f, 0.01f)
    }

    @Test
    fun `the grain is faint and premultiplied and the same every time`() {
        val color = Color(200, 100, 50, alpha = 0.2f)
        val pixels = grainPixels(color, 32)
        assertTrue(pixels.contentEquals(grainPixels(color, 32)))
        val alphas = (3 until pixels.size step 4).map { pixels[it].toInt() and 0xFF }
        assertTrue(alphas.max() <= 51 && alphas.distinct().size > 10, "${alphas.max()}")
        for (at in pixels.indices step 4) {
            assertTrue((pixels[at].toInt() and 0xFF) <= (pixels[at + 3].toInt() and 0xFF))
        }
    }

    @Test
    fun `shift turns a wheel sideways`() {
        val state = PanZoomState()
        scrollPanZoom(state, 0f, 1f, wheel = true, ctrl = false, shift = true, pointerX = 0f, pointerY = 0f)
        assertEquals(-48f to 0f, state.x to state.y)
    }

    @Test
    fun `ctrl and scroll zoom around the pointer`() {
        val state = PanZoomState()
        scrollPanZoom(state, 0f, -1f, wheel = true, ctrl = true, shift = false, pointerX = 100f, pointerY = 100f)
        assertClose(1.1f, state.scale)
        assertClose(100f, state.x + 100 * state.scale)

        scrollPanZoom(state, 0f, 1f, wheel = true, ctrl = true, shift = false, pointerX = 100f, pointerY = 100f)
        assertClose(1f, state.scale)
        assertClose(0f, state.x)
    }
}
