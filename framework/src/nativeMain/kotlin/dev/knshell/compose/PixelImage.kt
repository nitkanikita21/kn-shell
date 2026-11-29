// ---------------------------------------------------------------------------
// Renderings shown at the size of what they show: pictures with a known number of pixels for each
// logical one, brought to the pixels of the screen in one good step and put exactly on them. For
// looking at renderings, where a second round of resampling would hide what is being looked at.
//
// The picture is appended as a plain texture. GTK draws a *scaled* texture node in logical pixels
// first and enlarges that on a screen whose scale is not 1 (gsk_gpu_node_processor_add_texture_scale_node),
// which blurs everything.
// ---------------------------------------------------------------------------

@file:OptIn(ExperimentalForeignApi::class)

package dev.knshell.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toLong
import kotlinx.cinterop.value
import kn.gtk.GTypeQuery
import kn.gtk.GdkTexture
import kn.gtk.gdk_texture_new_for_pixbuf
import kn.gtk.gdk_pixbuf_scale_simple
import kn.gtk.gdk_pixbuf_new_from_file
import kn.gtk.gdk_pixbuf_get_width
import kn.gtk.gdk_pixbuf_get_height
import kn.gtk.GdkPixbuf
import kn.gtk.GdkInterpType
import kn.gtk.GSK_RECT_SNAP_ROUND
import kn.gtk.GtkOrientation
import kn.gtk.GtkSnapshot
import kn.gtk.GtkWidget
import kn.gtk.GtkWidgetClass
import kn.gtk.g_object_new_with_properties
import kn.gtk.g_object_unref
import kn.gtk.g_signal_connect_data
import kn.gtk.g_type_query
import kn.gtk.g_type_register_static_simple
import kn.gtk.gdk_surface_get_scale
import kn.gtk.graphene_rect_t
import kn.gtk.gtk_box_get_type
import kn.gtk.gtk_native_get_surface
import kn.gtk.gtk_snapshot_append_texture
import kn.gtk.gtk_snapshot_restore
import kn.gtk.gtk_snapshot_save
import kn.gtk.gtk_snapshot_set_snap
import kn.gtk.gtk_widget_get_native
import kn.gtk.gtk_widget_get_scale_factor
import kn.gtk.gtk_widget_queue_draw
import kn.gtk.gtk_widget_queue_resize
import kn.gtk.gtk_widget_set_layout_manager
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.ceil
import kotlin.math.min

/** One picture of a [PixelImage]: the file at [path], its corner at ([x], [y]) pixels of the canvas. */
data class PixelLayer(val path: String, val x: Int = 0, val y: Int = 0)

/** How a canvas of picture pixels is drawn: [unit] logical pixels for each, taking [width]×[height]. */
internal class PixelFit(val unit: Float, val width: Int, val height: Int)

/**
 * The fit of a canvas of [width]×[height] picture pixels, [density] of them for each logical pixel
 * of what they show, drawn [zoom] times that size. A canvas larger than [maxWidth] or [maxHeight]
 * logical pixels is shrunk to fit them; 0 sets no limit.
 */
internal fun pixelFit(width: Int, height: Int, zoom: Int, density: Int, maxWidth: Int, maxHeight: Int): PixelFit {
    var unit = zoom / density.coerceAtLeast(1).toFloat()
    if (maxWidth > 0 && width > 0) unit = min(unit, maxWidth / width.toFloat())
    if (maxHeight > 0 && height > 0) unit = min(unit, maxHeight / height.toFloat())
    // A hair off a whole number is a rounding error, not a pixel more.
    fun logical(pixels: Int) = ceil(pixels * unit - 0.001f).toInt().coerceAtLeast(0)
    return PixelFit(unit, logical(width), logical(height))
}

/**
 * The pixels of the screen a side of [pixels] picture pixels takes, when each takes [each] of them.
 * Zero only for an empty side.
 */
internal fun screenPixels(pixels: Int, each: Float): Int =
    if (pixels <= 0) 0 else (pixels * each).roundToInt().coerceAtLeast(1)

/** Whether a picture pixel is a whole number of screen pixels, two or more, to be seen as squares. */
internal fun squared(each: Float): Boolean = each >= 2f && abs(each - each.roundToInt()) < 0.001f

/**
 * [layers] on a canvas of [width]×[height] picture pixels, later ones on top. [density] picture
 * pixels make a logical pixel, so the canvas is shown at the size of what it was rendered from,
 * [zoom] times that, or shrunk to [maxWidth] and [maxHeight]. Whatever the screen's scale, each
 * picture is resampled once, to exactly the screen pixels it covers; a whole enlargement keeps its
 * pixels as squares.
 *
 * A file is read once: give the composable a new `key` when its content changes.
 */
@Composable
fun PixelImage(
    layers: List<PixelLayer>,
    width: Int,
    height: Int,
    modifier: Modifier = Modifier,
    density: Int = 1,
    zoom: Int = 1,
    maxWidth: Int = 0,
    maxHeight: Int = 0,
) {
    ComposeNode<GtkPixelImageNode, GtkApplier>(
        factory = { GtkPixelImageNode().plain() },
        update = {
            set(layers) { load(it) }
            set(PixelSize(width, height, zoom, density, maxWidth, maxHeight)) { resize(it) }
            set(modifier) { applyModifier(it) }
        },
    )
}

internal data class PixelSize(
    val width: Int,
    val height: Int,
    val zoom: Int,
    val density: Int,
    val maxWidth: Int,
    val maxHeight: Int,
)

/** The nodes behind the live widgets of [pixelImageType], by widget address. */
private val pixelImages = mutableMapOf<Long, GtkPixelImageNode>()

private val pixelImageType: ULong by lazy {
    memScoped {
        val parent = alloc<GTypeQuery>()
        g_type_query(gtk_box_get_type(), parent.ptr)
        g_type_register_static_simple(
            parent_type = gtk_box_get_type(),
            type_name = "KnPixelImage",
            class_size = parent.class_size,
            class_init = staticCFunction { klass: COpaquePointer?, _: COpaquePointer? ->
                val widgetClass = klass!!.reinterpret<GtkWidgetClass>().pointed
                widgetClass.measure = staticCFunction(::pixelImageMeasure)
                widgetClass.snapshot = staticCFunction(::pixelImageSnapshot)
            }.reinterpret(),
            instance_size = parent.instance_size,
            instance_init = null,
            flags = 0u,
        )
    }
}

@Suppress("UNUSED_PARAMETER")
private fun pixelImageMeasure(
    widget: CPointer<GtkWidget>?,
    orientation: GtkOrientation,
    forSize: Int,
    minimum: CPointer<IntVar>?,
    natural: CPointer<IntVar>?,
    minimumBaseline: CPointer<IntVar>?,
    naturalBaseline: CPointer<IntVar>?,
) {
    val fit = widget?.let { pixelImages[it.toLong()] }?.fit()
    val size = when {
        fit == null -> 0
        orientation == GtkOrientation.GTK_ORIENTATION_HORIZONTAL -> fit.width
        else -> fit.height
    }
    minimum?.pointed?.value = size
    natural?.pointed?.value = size
    minimumBaseline?.pointed?.value = -1
    naturalBaseline?.pointed?.value = -1
}

private fun pixelImageSnapshot(widget: CPointer<GtkWidget>?, snapshot: CPointer<GtkSnapshot>?) {
    if (widget == null || snapshot == null) return
    pixelImages[widget.toLong()]?.draw(snapshot)
}

/** A layer as read from its file, and as resampled for the screen it was last drawn on. */
private class LoadedLayer(val source: CPointer<GdkPixbuf>, val x: Int, val y: Int) {
    private var texture: CPointer<GdkTexture>? = null
    private var textureWidth = 0
    private var textureHeight = 0
    private var textureSquares = false

    /**
     * The layer in [width]×[height] pixels, made when it is not the one at hand. With [squares] each
     * pixel of the file stays a block of one colour.
     */
    fun at(width: Int, height: Int, squares: Boolean): CPointer<GdkTexture>? {
        texture?.let { if (width == textureWidth && height == textureHeight && squares == textureSquares) return it }
        dropTexture()
        val own = width == gdk_pixbuf_get_width(source) && height == gdk_pixbuf_get_height(source)
        val method = if (squares) GdkInterpType.GDK_INTERP_NEAREST else GdkInterpType.GDK_INTERP_BILINEAR
        val scaled = if (own) null else gdk_pixbuf_scale_simple(source, width, height, method)
        val made = gdk_texture_new_for_pixbuf(scaled ?: source)
        scaled?.let { g_object_unref(it.reinterpret()) }
        texture = made
        textureWidth = width
        textureHeight = height
        textureSquares = squares
        return made
    }

    private fun dropTexture() {
        texture?.let { g_object_unref(it.reinterpret()) }
        texture = null
    }

    fun release() {
        dropTexture()
        g_object_unref(source.reinterpret())
    }
}

internal class GtkPixelImageNode : GtkNode(newPixelImageWidget()) {
    private var loaded = emptyList<LoadedLayer>()
    private var size = PixelSize(0, 0, 1, 1, 0, 0)

    init {
        pixelImages[widget.toLong()] = this
        // The screen's scale is known once the widget is on one, and may change with the screen.
        val changed = staticCFunction { widget: CPointer<GtkWidget>? -> gtk_widget_queue_draw(widget) }
        g_signal_connect_data(widget.reinterpret(), "realize", changed.reinterpret(), null, null, 0u)
        val moved = staticCFunction { widget: CPointer<GtkWidget>?, _: COpaquePointer?, _: COpaquePointer? ->
            gtk_widget_queue_draw(widget)
        }
        g_signal_connect_data(widget.reinterpret(), "notify::scale-factor", moved.reinterpret(), null, null, 0u)
    }

    fun load(layers: List<PixelLayer>) {
        release()
        // A file that is not there, or not a picture, leaves its place empty.
        loaded = layers.mapNotNull { layer ->
            gdk_pixbuf_new_from_file(layer.path, null)?.let { LoadedLayer(it, layer.x, layer.y) }
        }
        gtk_widget_queue_draw(widget)
    }

    fun resize(size: PixelSize) {
        this.size = size
        gtk_widget_queue_resize(widget)
        gtk_widget_queue_draw(widget)
    }

    private fun scale(): Float {
        val surface = gtk_widget_get_native(widget)?.let { gtk_native_get_surface(it) }
        return surface?.let { gdk_surface_get_scale(it).toFloat() } ?: gtk_widget_get_scale_factor(widget).toFloat()
    }

    fun fit(): PixelFit = pixelFit(size.width, size.height, size.zoom, size.density, size.maxWidth, size.maxHeight)

    fun draw(snapshot: CPointer<GtkSnapshot>) {
        val scale = scale()
        // Screen pixels for one picture pixel.
        val each = fit().unit * scale
        val squares = squared(each)
        gtk_snapshot_save(snapshot)
        // Onto whole screen pixels wherever the widget happens to be, also after it was scrolled.
        gtk_snapshot_set_snap(snapshot, GSK_RECT_SNAP_ROUND.toUInt())
        memScoped {
            val bounds = alloc<graphene_rect_t>()
            loaded.forEach { layer ->
                val width = screenPixels(gdk_pixbuf_get_width(layer.source), each)
                val height = screenPixels(gdk_pixbuf_get_height(layer.source), each)
                if (width <= 0 || height <= 0) return@forEach
                // Resampled here, once, to the pixels it covers: the renderer only copies them.
                val texture = layer.at(width, height, squares) ?: return@forEach
                bounds.origin.x = (layer.x * each).roundToInt() / scale
                bounds.origin.y = (layer.y * each).roundToInt() / scale
                bounds.size.width = width / scale
                bounds.size.height = height / scale
                gtk_snapshot_append_texture(snapshot, texture, bounds.ptr)
            }
        }
        gtk_snapshot_restore(snapshot)
    }

    private fun release() {
        loaded.forEach { it.release() }
        loaded = emptyList()
    }

    override fun cancelAnimations() {
        super.cancelAnimations()
        pixelImages.remove(widget.toLong())
        release()
    }
}

private fun newPixelImageWidget(): CPointer<GtkWidget> {
    val widget: CPointer<GtkWidget> = checkNotNull(g_object_new_with_properties(pixelImageType, 0u, null, null)).reinterpret()
    gtk_widget_set_layout_manager(widget, null)
    return widget
}
