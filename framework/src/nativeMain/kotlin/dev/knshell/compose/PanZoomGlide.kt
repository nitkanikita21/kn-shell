// ---------------------------------------------------------------------------
// How a `PanZoom` runs on after a swipe of a touchpad: its speed halves again and again until it is
// too slow to see. Plain arithmetic.
// ---------------------------------------------------------------------------

package dev.knshell.compose

import kotlin.math.exp
import kotlin.math.hypot

/** The time in which the speed falls to 1/e of what it was, in milliseconds: as in a GTK scroll view. */
private const val SLOWING_MS = 250f

/** Slower than this, in pixels per millisecond, is standing still. */
private const val STILL = 0.02f

/** A movement that starts at ([vx], [vy]) pixels per millisecond and dies down. */
internal class PanZoomGlide(private var vx: Float, private var vy: Float) {
    val done: Boolean get() = hypot(vx, vy) < STILL

    /** The way covered in the next [milliseconds], which then are past. */
    fun advance(milliseconds: Float): Pair<Float, Float> {
        val left = exp(-milliseconds.coerceAtLeast(0f) / SLOWING_MS)
        val covered = SLOWING_MS * (1 - left)
        val way = vx * covered to vy * covered
        vx *= left
        vy *= left
        return way
    }
}
