package dev.knshell.app.ui

import dev.knshell.compose.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EffectsTest {
    private val a = Color(255, 0, 0)
    private val b = Color(0, 0, 255)

    @Test
    fun aGradientGoesFromTheColourToTheAccent() {
        assertEquals(listOf(a to 0f, b to 1f), effectStops(Effect.Gradient, a, b))
    }

    @Test
    fun effectsWithoutAGradientHaveNoStops() {
        assertNull(effectStops(Effect.Glow, a, b))
        assertNull(effectStops(Effect.None, a, b))
    }
}
