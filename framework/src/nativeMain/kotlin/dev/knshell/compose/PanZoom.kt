// ---------------------------------------------------------------------------
// A viewport over content larger than itself: dragged around, scrolled and zoomed. The content is a
// live widget tree placed with a GTK transform, so it stays sharp and clickable at any scale.
// ---------------------------------------------------------------------------

@file:OptIn(ExperimentalForeignApi::class)

package dev.knshell.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import kotlinx.cinterop.DoubleVar
import kn.gtk.GTK_EVENT_CONTROLLER_SCROLL_KINETIC
import kn.gtk.GtkGesture
import kn.gtk.GTK_PICK_DEFAULT
import kn.gtk.GtkPropagationPhase
import kn.gtk.GtkSnapshot
import kn.gtk.g_get_monotonic_time
import kn.gtk.g_type_check_instance_is_a
import kn.gtk.gdk_event_get_surface
import kn.gtk.gtk_adjustment_get_page_size
import kn.gtk.gtk_adjustment_get_upper
import kn.gtk.gtk_event_controller_get_current_event
import kn.gtk.gtk_event_controller_set_propagation_phase
import kn.gtk.gtk_gesture_get_bounding_box_center
import kn.gtk.gtk_gesture_zoom_new
import kn.gtk.gtk_native_get_surface
import kn.gtk.gtk_scrolled_window_get_hadjustment
import kn.gtk.gtk_scrolled_window_get_type
import kn.gtk.gtk_scrolled_window_get_vadjustment
import kn.gtk.gtk_widget_get_height
import kn.gtk.gtk_widget_get_native
import kn.gtk.gtk_widget_get_next_sibling
import kn.gtk.gtk_widget_get_parent
import kn.gtk.gtk_widget_get_width
import kn.gtk.gtk_widget_pick
import kn.gtk.gtk_widget_queue_draw
import kn.gtk.gtk_widget_snapshot_child
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import androidx.compose.runtime.remember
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
import kn.gtk.GDK_CONTROL_MASK
import kn.gtk.GDK_SHIFT_MASK
import kn.gtk.GTK_EVENT_CONTROLLER_SCROLL_BOTH_AXES
import kn.gtk.GtkOverflow
import kn.gtk.GTypeQuery
import kn.gtk.GdkScrollUnit
import kn.gtk.GtkEventController
import kn.gtk.GtkOrientation
import kn.gtk.GtkWidget
import kn.gtk.GtkWidgetClass
import kn.gtk.g_object_new_with_properties
import kn.gtk.g_signal_connect_data
import kn.gtk.g_type_query
import kn.gtk.g_type_register_static_simple
import kn.gtk.graphene_point_t
import kn.gtk.gsk_transform_scale
import kn.gtk.gsk_transform_translate
import kn.gtk.gtk_box_append
import kn.gtk.gtk_box_get_type
import kn.gtk.gtk_box_insert_child_after
import kn.gtk.gtk_box_remove
import kn.gtk.gtk_event_controller_get_current_event_state
import kn.gtk.gtk_event_controller_motion_new
import kn.gtk.gtk_event_controller_scroll_get_unit
import kn.gtk.gtk_event_controller_scroll_new
import kn.gtk.gtk_gesture_drag_new
import kn.gtk.gtk_widget_add_controller
import kn.gtk.gtk_widget_allocate
import kn.gtk.gtk_widget_get_first_child
import kn.gtk.gtk_widget_measure
import kn.gtk.gtk_widget_queue_allocate
import kn.gtk.gtk_widget_set_cursor_from_name
import kn.gtk.gtk_widget_set_layout_manager
import kn.gtk.gtk_widget_set_overflow
import kotlin.math.pow
import kotlin.math.roundToInt

/** How much one notch of a wheel zooms, and how far it scrolls, in pixels. */
private const val ZOOM_PER_NOTCH = 1.1f
private const val PIXELS_PER_NOTCH = 48f

/** The distance a touchpad travels for one zoom notch. */
private const val PIXELS_PER_ZOOM_NOTCH = 40f

/** How much farther the view moves than the touchpad reports: its units are much shorter than a notch. */
private const val TOUCHPAD_SPEED = 2.5f

/** A lift slower than this leaves the view where the fingers left it, in pixels per millisecond. */
private const val SLOWEST_FLING = 0.4f

/** No swipe runs on faster than this, so it covers 1000 pixels at most. */
private const val FASTEST_FLING = 4f

/** Fingers that were still this long before the lift were not flicking, in microseconds. */
private const val RESTED_US = 80_000L

/** A scroll this soon after one that moved the view belongs to the same swipe, in microseconds. */
private const val SAME_SWIPE_US = 250_000L

/**
 * Shows [content] at its natural size inside a viewport that takes the room it is given: drag the
 * empty parts, scroll or swipe with two fingers to move around, pinch or Ctrl+scroll to zoom around
 * the pointer. A swipe on a touchpad runs on for a moment after the fingers are lifted.
 *
 * Widgets inside keep working and a drag on them stays theirs. A scroll moves the view even over a
 * control such as a slider; only a scrollable area that has somewhere to go keeps it. [state] reads
 * and moves the view, [background] is painted behind the content.
 *
 * The viewport has no natural size: give it `weight()` or `expand()`.
 */
@Composable
fun PanZoom(
    state: PanZoomState = remember { PanZoomState() },
    modifier: Modifier = Modifier,
    background: PanZoomBackground = PanZoomBackground.None,
    content: @Composable () -> Unit,
) {
    val glide = state.glide
    LaunchedEffect(glide) {
        if (glide == null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (state.glide === glide) {
            val now = withFrameNanos { it }
            state.glideFor((now - last) / 1_000_000f)
            last = now
        }
    }
    // Read here, so that a change recomposes and the node places the content again.
    val placement = Triple(state.x, state.y, state.scale)
    ComposeNode<GtkPanZoomNode, GtkApplier>(
        factory = { GtkPanZoomNode().plain() },
        update = {
            set(state) { bind(it) }
            set(placement) { place() }
            set(background) { paint(it) }
            set(modifier) { applyModifier(it) }
        },
    ) {
        // One child to place: the content, as large as it wants to be.
        Column { content() }
    }
}

/**
 * Moves or zooms [state] for a scroll of ([dx], [dy]): notches of a wheel when [wheel], else
 * pixels. With [ctrl] it zooms around ([pointerX], [pointerY]); [shift] turns a wheel sideways.
 */
internal fun scrollPanZoom(
    state: PanZoomState,
    dx: Float,
    dy: Float,
    wheel: Boolean,
    ctrl: Boolean,
    shift: Boolean,
    pointerX: Float,
    pointerY: Float,
) {
    if (ctrl) {
        val notches = if (wheel) dy else dy / PIXELS_PER_ZOOM_NOTCH
        state.zoomBy(ZOOM_PER_NOTCH.pow(-notches), pointerX, pointerY)
        return
    }
    val step = if (wheel) PIXELS_PER_NOTCH else TOUCHPAD_SPEED
    val sideways = shift && dx == 0f
    state.panBy(-(if (sideways) dy else dx) * step, -(if (sideways) 0f else dy) * step)
}

/**
 * One step of a pinch: the fingers moved by ([movedX], [movedY]) to ([centerX], [centerY]), and the
 * view is to be drawn at [scale], around that point.
 */
internal fun pinchPanZoom(
    state: PanZoomState,
    scale: Float,
    centerX: Float,
    centerY: Float,
    movedX: Float,
    movedY: Float,
) {
    state.panBy(movedX, movedY)
    state.zoomTo(scale, centerX, centerY)
}

/**
 * The speed the view keeps after a swipe, in its pixels per millisecond, or zero for none. ([vx],
 * [vy]) is what GTK reports in `decelerate`: touchpad units per **second** (its documentation says
 * per millisecond, its code divides by seconds), with the sign of the scroll, so against the way the
 * view moves. [stillFor] is how long ago the view last moved, in microseconds: GTK takes the speed
 * of the last movement even after the fingers have rested.
 */
internal fun flingVelocity(vx: Float, vy: Float, stillFor: Long): Pair<Float, Float> {
    val x = -vx * TOUCHPAD_SPEED / 1000f
    val y = -vy * TOUCHPAD_SPEED / 1000f
    val speed = hypot(x, y)
    if (stillFor > RESTED_US || speed < SLOWEST_FLING) return 0f to 0f
    val limit = min(1f, FASTEST_FLING / speed)
    return x * limit to y * limit
}

/** The nodes behind the live widgets of [panZoomType], by widget address. */
internal val panZooms = mutableMapOf<Long, GtkPanZoomNode>()

/**
 * A `GtkBox` without a layout manager, which makes GTK ask the class itself how large it is (not at
 * all: the viewport takes what it gets) and where its child goes.
 */
private val panZoomType: ULong by lazy {
    memScoped {
        val parent = alloc<GTypeQuery>()
        g_type_query(gtk_box_get_type(), parent.ptr)
        g_type_register_static_simple(
            parent_type = gtk_box_get_type(),
            type_name = "KnPanZoom",
            class_size = parent.class_size,
            class_init = staticCFunction { klass: COpaquePointer?, _: COpaquePointer? ->
                val widgetClass = klass!!.reinterpret<GtkWidgetClass>().pointed
                widgetClass.measure = staticCFunction(::panZoomMeasure)
                widgetClass.size_allocate = staticCFunction(::panZoomAllocate)
                widgetClass.snapshot = staticCFunction(::panZoomSnapshot)
            }.reinterpret(),
            instance_size = parent.instance_size,
            instance_init = null,
            flags = 0u,
        )
    }
}

@Suppress("UNUSED_PARAMETER")
private fun panZoomMeasure(
    widget: CPointer<GtkWidget>?,
    orientation: GtkOrientation,
    forSize: Int,
    minimum: CPointer<IntVar>?,
    natural: CPointer<IntVar>?,
    minimumBaseline: CPointer<IntVar>?,
    naturalBaseline: CPointer<IntVar>?,
) {
    minimum?.pointed?.value = 0
    natural?.pointed?.value = 0
    minimumBaseline?.pointed?.value = -1
    naturalBaseline?.pointed?.value = -1
}

@Suppress("UNUSED_PARAMETER")
private fun panZoomAllocate(widget: CPointer<GtkWidget>?, width: Int, height: Int, baseline: Int) {
    val box = widget ?: return
    val state = panZooms[box.toLong()]?.state ?: return
    state.viewportWidth = width
    state.viewportHeight = height
    val child = gtk_widget_get_first_child(box) ?: return
    memScoped {
        val minimum = alloc<IntVar>()
        val natural = alloc<IntVar>()
        gtk_widget_measure(child, GtkOrientation.GTK_ORIENTATION_HORIZONTAL, -1, minimum.ptr, natural.ptr, null, null)
        val childWidth = maxOf(minimum.value, natural.value)
        gtk_widget_measure(child, GtkOrientation.GTK_ORIENTATION_VERTICAL, childWidth, minimum.ptr, natural.ptr, null, null)
        val childHeight = maxOf(minimum.value, natural.value)
        state.contentWidth = childWidth
        state.contentHeight = childHeight
        val origin = alloc<graphene_point_t>()
        // Whole pixels: text between two pixels is drawn blurred.
        origin.x = state.x.roundToInt().toFloat()
        origin.y = state.y.roundToInt().toFloat()
        val moved = gsk_transform_translate(null, origin.ptr)
        // The child takes the transform over.
        gtk_widget_allocate(child, childWidth, childHeight, -1, gsk_transform_scale(moved, state.scale, state.scale))
    }
}

private fun panZoomSnapshot(widget: CPointer<GtkWidget>?, snapshot: CPointer<GtkSnapshot>?) {
    if (widget == null || snapshot == null) return
    panZooms[widget.toLong()]?.paintBackground(snapshot)
    var child = gtk_widget_get_first_child(widget)
    while (child != null) {
        gtk_widget_snapshot_child(widget, child, snapshot)
        child = gtk_widget_get_next_sibling(child)
    }
}

internal class GtkPanZoomNode : GtkNode(newPanZoomWidget()) {
    var state: PanZoomState? = null
        private set

    private var pointerX = 0f
    private var pointerY = 0f
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var background: PanZoomBackground = PanZoomBackground.None

    /** When a scroll last moved the view, on GLib's clock. */
    private var scrolledAt = Long.MIN_VALUE / 2

    private var pinchStartScale = 1f
    private var pinchX = 0f
    private var pinchY = 0f

    init {
        panZooms[widget.toLong()] = this
        listenToScroll()
        listenToPointer()
        listenToDrag()
        listenToPinch()
    }

    fun paint(background: PanZoomBackground) {
        this.background = background
        gtk_widget_queue_draw(widget)
    }

    fun paintBackground(snapshot: CPointer<GtkSnapshot>) {
        val view = state ?: return
        val width = gtk_widget_get_width(widget)
        val height = gtk_widget_get_height(widget)
        background.paint(snapshot, width, height, view.x.roundToInt().toFloat(), view.y.roundToInt().toFloat(), view.scale)
    }

    /**
     * Whether a scrollable area under ([x], [y]) of the viewport can still move along the axis of
     * ([dx], [dy]). Then a scroll there is its own and does not move the view.
     */
    fun scrollsUnder(x: Float, y: Float, dx: Float, dy: Float): Boolean {
        var at = gtk_widget_pick(widget, x.toDouble(), y.toDouble(), GTK_PICK_DEFAULT)
        val scrolledWindow = gtk_scrolled_window_get_type()
        while (at != null && at != widget) {
            if (g_type_check_instance_is_a(at.reinterpret(), scrolledWindow) != 0) {
                val adjustment = if (abs(dy) >= abs(dx)) {
                    gtk_scrolled_window_get_vadjustment(at.reinterpret())
                } else {
                    gtk_scrolled_window_get_hadjustment(at.reinterpret())
                }
                if (gtk_adjustment_get_upper(adjustment) - gtk_adjustment_get_page_size(adjustment) > 0.5) return true
            }
            at = gtk_widget_get_parent(at)
        }
        return false
    }

    fun bind(state: PanZoomState) {
        this.state = state
        place()
    }

    fun place() {
        gtk_widget_queue_allocate(widget)
        gtk_widget_queue_draw(widget)
    }

    override fun attachChildAt(index: Int, child: CPointer<GtkWidget>) {
        gtk_box_insert_child_after(widget.reinterpret(), child, children.getOrNull(index - 1)?.widget)
    }

    override fun attachChild(child: CPointer<GtkWidget>) = gtk_box_append(widget.reinterpret(), child)

    override fun detachChild(child: CPointer<GtkWidget>) = gtk_box_remove(widget.reinterpret(), child)

    override fun cancelAnimations() {
        super.cancelAnimations()
        panZooms.remove(widget.toLong())
    }

    private fun listenToScroll() {
        val flags = GTK_EVENT_CONTROLLER_SCROLL_BOTH_AXES or GTK_EVENT_CONTROLLER_SCROLL_KINETIC
        val controller = gtk_event_controller_scroll_new(flags) ?: return
        // Before the widgets inside: a slider would otherwise take a swipe that passes over it.
        gtk_event_controller_set_propagation_phase(controller, GtkPropagationPhase.GTK_PHASE_CAPTURE)
        val swipeEnded = staticCFunction { _: COpaquePointer?, vx: Double, vy: Double, data: COpaquePointer? ->
            data?.let { panZooms[it.toLong()] }?.swipeEnded(vx.toFloat(), vy.toFloat())
            Unit
        }
        g_signal_connect_data(controller.reinterpret(), "decelerate", swipeEnded.reinterpret(), widget, null, 0u)
        val scrolled = staticCFunction { controller: CPointer<GtkEventController>?, dx: Double, dy: Double, data: COpaquePointer? ->
            val node = data?.let { panZooms[it.toLong()] }
            if (node == null) 0 else node.scrolled(controller!!, dx.toFloat(), dy.toFloat())
        }
        g_signal_connect_data(controller.reinterpret(), "scroll", scrolled.reinterpret(), widget, null, 0u)
        gtk_widget_add_controller(widget, controller)
    }

    /** The fingers left the touchpad at this speed, in its units per second. */
    private fun swipeEnded(vx: Float, vy: Float) {
        // `scrolledAt` is only set by a swipe that moved the view: one a scrollable area took, or a
        // zoom, finds it old and does not run on.
        val (x, y) = flingVelocity(vx, vy, stillFor = g_get_monotonic_time() - scrolledAt)
        state?.fling(x, y)
    }

    private fun scrolled(controller: CPointer<GtkEventController>, dx: Float, dy: Float): Int {
        val view = state ?: return 0
        // A popup is a surface of its own: what is scrolled in it is none of the view's business.
        val event = gtk_event_controller_get_current_event(controller)
        if (event != null && gdk_event_get_surface(event) != gtk_native_get_surface(gtk_widget_get_native(widget))) {
            return 0
        }
        val held = gtk_event_controller_get_current_event_state(controller)
        val zooming = held and GDK_CONTROL_MASK != 0u
        val now = g_get_monotonic_time()
        val swiping = now - scrolledAt <= SAME_SWIPE_US
        if (!zooming && !swiping && scrollsUnder(pointerX, pointerY, dx, dy)) return 0
        if (!zooming) scrolledAt = now
        scrollPanZoom(
            view,
            dx,
            dy,
            wheel = gtk_event_controller_scroll_get_unit(controller.reinterpret()) == GdkScrollUnit.GDK_SCROLL_UNIT_WHEEL,
            ctrl = zooming,
            shift = held and GDK_SHIFT_MASK != 0u,
            pointerX = pointerX,
            pointerY = pointerY,
        )
        // Used here: a scroll view around the viewport must not move as well.
        return 1
    }

    private fun listenToPointer() {
        val controller = gtk_event_controller_motion_new() ?: return
        val moved = staticCFunction { _: COpaquePointer?, x: Double, y: Double, data: COpaquePointer? ->
            data?.let { panZooms[it.toLong()] }?.let {
                it.pointerX = x.toFloat()
                it.pointerY = y.toFloat()
            }
            Unit
        }
        g_signal_connect_data(controller.reinterpret(), "motion", moved.reinterpret(), widget, null, 0u)
        gtk_widget_add_controller(widget, controller)
    }

    private fun listenToDrag() {
        val gesture = gtk_gesture_drag_new() ?: return
        val begin = staticCFunction { _: COpaquePointer?, _: Double, _: Double, data: COpaquePointer? ->
            data?.let { panZooms[it.toLong()] }?.let { node ->
                node.state?.stop()
                node.dragStartX = node.state?.x ?: 0f
                node.dragStartY = node.state?.y ?: 0f
            }
            Unit
        }
        val update = staticCFunction { _: COpaquePointer?, dx: Double, dy: Double, data: COpaquePointer? ->
            data?.let { panZooms[it.toLong()] }?.let { node ->
                gtk_widget_set_cursor_from_name(node.widget, "grabbing")
                node.state?.moveTo(node.dragStartX + dx.toFloat(), node.dragStartY + dy.toFloat())
            }
            Unit
        }
        val end = staticCFunction { _: COpaquePointer?, _: Double, _: Double, data: COpaquePointer? ->
            data?.let { panZooms[it.toLong()] }?.let { gtk_widget_set_cursor_from_name(it.widget, null) }
            Unit
        }
        for ((signal, handler) in listOf("drag-begin" to begin, "drag-update" to update, "drag-end" to end)) {
            g_signal_connect_data(gesture.reinterpret(), signal, handler.reinterpret(), widget, null, 0u)
        }
        gtk_widget_add_controller(widget, gesture.reinterpret())
    }

    /** Two fingers apart or together, on a touchpad or a touchscreen. */
    private fun listenToPinch() {
        val gesture = gtk_gesture_zoom_new() ?: return
        gtk_event_controller_set_propagation_phase(gesture.reinterpret(), GtkPropagationPhase.GTK_PHASE_CAPTURE)
        val begin = staticCFunction { gesture: CPointer<GtkGesture>?, _: COpaquePointer?, data: COpaquePointer? ->
            data?.let { panZooms[it.toLong()] }?.pinchBegan(gesture!!)
            Unit
        }
        val changed = staticCFunction { gesture: CPointer<GtkGesture>?, factor: Double, data: COpaquePointer? ->
            data?.let { panZooms[it.toLong()] }?.pinched(gesture!!, factor.toFloat())
            Unit
        }
        g_signal_connect_data(gesture.reinterpret(), "begin", begin.reinterpret(), widget, null, 0u)
        g_signal_connect_data(gesture.reinterpret(), "scale-changed", changed.reinterpret(), widget, null, 0u)
        gtk_widget_add_controller(widget, gesture.reinterpret())
    }

    private fun pinchBegan(gesture: CPointer<GtkGesture>) {
        val view = state ?: return
        view.stop()
        pinchStartScale = view.scale
        val (x, y) = center(gesture) ?: (pointerX to pointerY)
        pinchX = x
        pinchY = y
    }

    private fun pinched(gesture: CPointer<GtkGesture>, factor: Float) {
        val view = state ?: return
        val (x, y) = center(gesture) ?: (pinchX to pinchY)
        pinchPanZoom(view, pinchStartScale * factor, x, y, x - pinchX, y - pinchY)
        pinchX = x
        pinchY = y
    }

    private fun center(gesture: CPointer<GtkGesture>): Pair<Float, Float>? = memScoped {
        val x = alloc<DoubleVar>()
        val y = alloc<DoubleVar>()
        if (gtk_gesture_get_bounding_box_center(gesture, x.ptr, y.ptr) == 0) {
            null
        } else {
            x.value.toFloat() to y.value.toFloat()
        }
    }
}

private fun newPanZoomWidget(): CPointer<GtkWidget> {
    val widget: CPointer<GtkWidget> = checkNotNull(g_object_new_with_properties(panZoomType, 0u, null, null)).reinterpret()
    gtk_widget_set_layout_manager(widget, null)
    gtk_widget_set_overflow(widget, GtkOverflow.GTK_OVERFLOW_HIDDEN)
    return widget
}
