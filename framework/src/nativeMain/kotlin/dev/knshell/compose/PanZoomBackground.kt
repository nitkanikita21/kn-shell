// ---------------------------------------------------------------------------
// What a `PanZoom` paints behind its content: a grid of dots or the grain of paper. It moves with
// the content, so a pan is seen even where there is nothing.
// ---------------------------------------------------------------------------

@file:OptIn(ExperimentalForeignApi::class)

package dev.knshell.compose

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kn.gtk.GdkMemoryFormat
import kn.gtk.GdkRGBA
import kn.gtk.GdkTexture
import kn.gtk.GtkSnapshot
import kn.gtk.g_bytes_new
import kn.gtk.g_bytes_unref
import kn.gtk.gdk_memory_texture_new
import kn.gtk.graphene_rect_t
import kn.gtk.gtk_snapshot_append_color
import kn.gtk.gtk_snapshot_append_texture
import kn.gtk.gtk_snapshot_pop
import kn.gtk.gtk_snapshot_push_repeat
import kotlin.random.Random

/** What is behind the content of a [PanZoom], over the background colour of its modifier. */
sealed interface PanZoomBackground {
    data object None : PanZoomBackground

    /**
     * Square dots of [size] pixels every [spacing] pixels of the content. Zoomed far out, every
     * second one is left out until they are apart enough to be told from a tint.
     */
    data class Dots(val color: Color, val spacing: Int = 24, val size: Int = 2) : PanZoomBackground

    /** Fine noise as of paper, in [color] and no stronger than its alpha. It keeps its size at any zoom. */
    data class Grain(val color: Color) : PanZoomBackground
}

/** The closest two dots are drawn, in pixels of the viewport. */
private const val MIN_CELL = 14f

/** The side of the square of noise that is repeated. */
private const val GRAIN_TILE = 256

/** The distance between two dots [spacing] apart at [scale]. */
internal fun dotCell(spacing: Int, scale: Float): Float {
    var cell = spacing.coerceAtLeast(1) * scale
    while (cell < MIN_CELL) cell *= 2
    return cell
}

/**
 * The noise of [PanZoomBackground.Grain] as premultiplied RGBA, [side] pixels square. The same
 * colour gives the same noise, so a picture of it does not change between runs.
 */
internal fun grainPixels(color: Color, side: Int): ByteArray {
    val random = Random(side)
    val pixels = ByteArray(side * side * 4)
    for (at in pixels.indices step 4) {
        // Squared: mostly faint, with a few stronger flecks.
        val strength = random.nextFloat()
        val alpha = (strength * strength * color.alpha * 255).toInt().coerceIn(0, 255)
        pixels[at] = (color.r.coerceIn(0, 255) * alpha / 255).toByte()
        pixels[at + 1] = (color.g.coerceIn(0, 255) * alpha / 255).toByte()
        pixels[at + 2] = (color.b.coerceIn(0, 255) * alpha / 255).toByte()
        pixels[at + 3] = alpha.toByte()
    }
    return pixels
}

/** One texture per colour, made on first use and kept: there are only as many as themes. */
private val grainTextures = mutableMapOf<Color, CPointer<GdkTexture>>()

private fun grainTexture(color: Color): CPointer<GdkTexture> = grainTextures.getOrPut(color) {
    val pixels = grainPixels(color, GRAIN_TILE)
    val bytes = pixels.usePinned { g_bytes_new(it.addressOf(0), pixels.size.convert()) }
    val texture = gdk_memory_texture_new(
        GRAIN_TILE,
        GRAIN_TILE,
        GdkMemoryFormat.GDK_MEMORY_R8G8B8A8_PREMULTIPLIED,
        bytes,
        (GRAIN_TILE * 4).convert(),
    )!!
    g_bytes_unref(bytes)
    texture.reinterpret()
}

/** Paints this into a viewport of [width]×[height] whose content is at ([x], [y]), [scale] times its size. */
internal fun PanZoomBackground.paint(
    snapshot: CPointer<GtkSnapshot>,
    width: Int,
    height: Int,
    x: Float,
    y: Float,
    scale: Float,
) {
    if (this == PanZoomBackground.None || width <= 0 || height <= 0) return
    memScoped {
        val all = alloc<graphene_rect_t>().apply { set(0f, 0f, width.toFloat(), height.toFloat()) }
        val cell = alloc<graphene_rect_t>()
        when (val paint = this@paint) {
            PanZoomBackground.None -> Unit
            is PanZoomBackground.Dots -> {
                val side = dotCell(paint.spacing, scale)
                val left = x.mod(side)
                val top = y.mod(side)
                cell.set(left, top, side, side)
                val dot = alloc<graphene_rect_t>().apply { set(left, top, paint.size.toFloat(), paint.size.toFloat()) }
                val color = alloc<GdkRGBA>().apply {
                    red = paint.color.r / 255f
                    green = paint.color.g / 255f
                    blue = paint.color.b / 255f
                    alpha = paint.color.alpha
                }
                gtk_snapshot_push_repeat(snapshot, all.ptr, cell.ptr)
                gtk_snapshot_append_color(snapshot, color.ptr, dot.ptr)
                gtk_snapshot_pop(snapshot)
            }
            is PanZoomBackground.Grain -> {
                val side = GRAIN_TILE.toFloat()
                // Whole pixels, or the noise is smeared into a tint.
                cell.set(x.toInt().mod(GRAIN_TILE).toFloat(), y.toInt().mod(GRAIN_TILE).toFloat(), side, side)
                gtk_snapshot_push_repeat(snapshot, all.ptr, cell.ptr)
                gtk_snapshot_append_texture(snapshot, grainTexture(paint.color), cell.ptr)
                gtk_snapshot_pop(snapshot)
            }
        }
    }
}

private fun graphene_rect_t.set(x: Float, y: Float, width: Float, height: Float) {
    origin.x = x
    origin.y = y
    size.width = width
    size.height = height
}
