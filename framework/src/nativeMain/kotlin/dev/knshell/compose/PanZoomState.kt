// ---------------------------------------------------------------------------
// Where the content of a `PanZoom` is and how large it is drawn. Plain arithmetic, no widgets.
// ---------------------------------------------------------------------------

package dev.knshell.compose

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.min

/**
 * The view of a [PanZoom]: the content's top left corner sits at ([x], [y]) of the viewport and the
 * content is drawn [scale] times its natural size.
 */
@Stable
class PanZoomState(x: Float = 0f, y: Float = 0f, scale: Float = 1f) {
    var x by mutableStateOf(x)
        private set
    var y by mutableStateOf(y)
        private set
    var scale by mutableStateOf(scale.coerceIn(MIN_SCALE, MAX_SCALE))
        private set

    /** The size of the viewport, as last laid out; 0 before that. */
    var viewportWidth: Int = 0
        internal set
    var viewportHeight: Int = 0
        internal set

    /** The natural size of the content, as last laid out; 0 before that. */
    var contentWidth: Int = 0
        internal set
    var contentHeight: Int = 0
        internal set

    /** The movement still going after a swipe, which any other move ends. */
    internal var glide by mutableStateOf<PanZoomGlide?>(null)
        private set

    fun moveTo(x: Float, y: Float) {
        stop()
        this.x = x
        this.y = y
    }

    fun panBy(dx: Float, dy: Float) = moveTo(x + dx, y + dy)

    /** Ends what is left of a swipe: the view stays where it is. */
    fun stop() {
        glide = null
    }

    /** Lets the view run on at ([vx], [vy]) pixels per millisecond, slowing down. */
    internal fun fling(vx: Float, vy: Float) {
        glide = PanZoomGlide(vx, vy).takeUnless { it.done }
    }

    /** Moves along the [glide] by [milliseconds] of it. */
    internal fun glideFor(milliseconds: Float) {
        val running = glide ?: return
        val (dx, dy) = running.advance(milliseconds)
        x += dx
        y += dy
        if (running.done) stop()
    }

    /**
     * Draws the content at [target], within [MIN_SCALE] and [MAX_SCALE]. What is at ([aroundX],
     * [aroundY]) of the viewport stays there; by default that is its middle.
     */
    fun zoomTo(target: Float, aroundX: Float = viewportWidth / 2f, aroundY: Float = viewportHeight / 2f) {
        val next = target.coerceIn(MIN_SCALE, MAX_SCALE)
        val ratio = next / scale
        moveTo(aroundX - (aroundX - x) * ratio, aroundY - (aroundY - y) * ratio)
        scale = next
    }

    fun zoomBy(factor: Float, aroundX: Float = viewportWidth / 2f, aroundY: Float = viewportHeight / 2f) =
        zoomTo(scale * factor, aroundX, aroundY)

    /**
     * Shows all of the content with [margin] pixels around it, never larger than its natural size.
     * Does nothing before the first layout.
     */
    fun fit(margin: Int = 24) {
        if (viewportWidth <= 0 || viewportHeight <= 0 || contentWidth <= 0 || contentHeight <= 0) return
        val wide = (viewportWidth - 2 * margin).coerceAtLeast(1) / contentWidth.toFloat()
        val tall = (viewportHeight - 2 * margin).coerceAtLeast(1) / contentHeight.toFloat()
        scale = min(1f, min(wide, tall)).coerceIn(MIN_SCALE, MAX_SCALE)
        moveTo(margin.toFloat(), margin.toFloat())
    }

    companion object {
        const val MIN_SCALE = 0.1f
        const val MAX_SCALE = 4f
    }
}
