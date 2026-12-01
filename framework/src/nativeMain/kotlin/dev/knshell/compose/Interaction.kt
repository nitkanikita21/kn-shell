@file:OptIn(ExperimentalForeignApi::class)

package dev.knshell.compose

import kotlinx.cinterop.toKString
import platform.posix.getenv
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.staticCFunction
import kn.gtk.GtkEventController
import kn.gtk.GtkGesture
import kn.gtk.GTK_EVENT_CONTROLLER_SCROLL_BOTH_AXES
import kn.gtk.GtkWidget
import kn.gtk.gtk_event_controller_motion_new
import kn.gtk.gtk_event_controller_scroll_new
import kn.gtk.gtk_gesture_click_new
import kn.gtk.gtk_gesture_drag_new
import kn.gtk.GtkEventSequenceState
import kn.gtk.gtk_gesture_set_state
import kn.gtk.gtk_gesture_single_set_button
import kn.gtk.gtk_widget_add_controller
import kn.gtk.gtk_widget_set_cursor_from_name

/** `Modifier.onClick { … }` on any widget. */
internal data class ClickElement(val handler: () -> Unit) : ModifierElement

/** `Modifier.onSecondaryClick { x, y -> … }` on any widget. */
internal data class SecondaryClickElement(val handler: (Double, Double) -> Unit) : ModifierElement

/** `Modifier.onHover { … }` on any widget. */
internal data class HoverElement(
    val onEnter: (() -> Unit)?,
    val onExit: (() -> Unit)?,
) : ModifierElement

/** `Modifier.onPointerMove { x, y -> }`: where the pointer is, in the widget's coordinates. */
internal data class PointerMoveElement(val handler: (Double, Double) -> Unit) : ModifierElement

/** `Modifier.cursor("pointer")` — GTK does not support the CSS `cursor` property. */
internal data class CursorElement(val name: String?) : ModifierElement

/** `Modifier.onScroll { dx, dy -> … }`: wheel and touchpad deltas, in GTK's units. */
internal data class ScrollElement(val handler: (Double, Double) -> Unit) : ModifierElement

/** `Modifier.onDrag(…)`: the offsets of [onUpdate] are measured from where the drag started. */
internal data class DragElement(
    val onStart: (() -> Unit)?,
    val onUpdate: (Double, Double) -> Unit,
    val onEnd: (() -> Unit)?,
) : ModifierElement

/** `GDK_BUTTON_SECONDARY`. */
private const val SECONDARY_BUTTON: UInt = 3u

/** Click / hover / cursor / scroll / drag wiring for one widget; lives as long as the [InlineStyle]. */
internal class InteractionState(internal val widget: CPointer<GtkWidget>) {
    private var clickHandler: (() -> Unit)? = null
    private var hoverEnter: (() -> Unit)? = null
    private var hoverExit: (() -> Unit)? = null
    private var scrollHandler: ((Double, Double) -> Unit)? = null
    private var moveHandler: ((Double, Double) -> Unit)? = null
    private var drag: DragElement? = null
    private var secondaryHandler: ((Double, Double) -> Unit)? = null
    private var secondaryGesture: CPointer<GtkGesture>? = null

    private var clickGesture: CPointer<GtkGesture>? = null
    private var motionController: CPointer<GtkEventController>? = null
    private var scrollController: CPointer<GtkEventController>? = null
    private var dragGesture: CPointer<GtkGesture>? = null
    private var cursorName: String? = null
    private var cursorBound = false

    fun bind(
        click: (() -> Unit)?,
        enter: (() -> Unit)?,
        exit: (() -> Unit)?,
        cursor: String?,
        scroll: ((Double, Double) -> Unit)? = null,
        dragHandlers: DragElement? = null,
        move: ((Double, Double) -> Unit)? = null,
        secondary: ((Double, Double) -> Unit)? = null,
    ) {
        secondaryHandler = secondary
        if (secondary != null) ensureSecondaryGesture()
        clickHandler = click
        hoverEnter = enter
        hoverExit = exit
        scrollHandler = scroll
        drag = dragHandlers

        if (click != null) ensureClickGesture()
        moveHandler = move
        if (enter != null || exit != null || move != null) ensureMotionController()
        if (scroll != null) ensureScrollController()
        if (dragHandlers != null) ensureDragGesture()
        bindCursor(cursor)
    }

    private fun ensureScrollController() {
        if (scrollController != null) return
        val controller = gtk_event_controller_scroll_new(GTK_EVENT_CONTROLLER_SCROLL_BOTH_AXES)
            ?: return
        scrollController = controller
        val scrolled = staticCFunction { _: COpaquePointer?, dx: Double, dy: Double, data: COpaquePointer? ->
            data?.asStableRef<InteractionState>()?.get()?.scrollHandler?.invoke(dx, dy)
            0 // FALSE: the event goes on to the scroll view around the widget
        }
        connectSignal(controller, "scroll", this, scrolled)
        gtk_widget_add_controller(widget, controller)
    }

    private fun ensureDragGesture() {
        if (dragGesture != null) return
        val gesture = gtk_gesture_drag_new() ?: return
        dragGesture = gesture
        val begin = staticCFunction { _: COpaquePointer?, _: Double, _: Double, data: COpaquePointer? ->
            data?.asStableRef<InteractionState>()?.get()?.drag?.onStart?.invoke()
            Unit
        }
        val update = staticCFunction { _: COpaquePointer?, offsetX: Double, offsetY: Double, data: COpaquePointer? ->
            data?.asStableRef<InteractionState>()?.get()?.drag?.onUpdate?.invoke(offsetX, offsetY)
            Unit
        }
        val end = staticCFunction { _: COpaquePointer?, _: Double, _: Double, data: COpaquePointer? ->
            data?.asStableRef<InteractionState>()?.get()?.drag?.onEnd?.invoke()
            Unit
        }
        for ((signal, handler) in listOf("drag-begin" to begin, "drag-update" to update, "drag-end" to end)) {
            connectSignal(gesture, signal, this, handler)
        }
        gtk_widget_add_controller(widget, gesture.reinterpret<GtkEventController>())
    }

    /** Whether a `Modifier.onSecondaryClick` handler is bound. */
    internal val hasSecondaryClickHandler: Boolean get() = secondaryHandler != null

    /** Runs the `Modifier.onSecondaryClick` handler as a click at the widget's origin would. */
    internal fun invokeSecondaryClick() {
        secondaryHandler?.invoke(0.0, 0.0)
    }

    private fun ensureSecondaryGesture() {
        if (secondaryGesture != null) return
        val gesture = gtk_gesture_click_new() ?: return
        secondaryGesture = gesture
        gtk_gesture_single_set_button(gesture.reinterpret(), SECONDARY_BUTTON)
        val pressed = staticCFunction { _: COpaquePointer?, _: Int, x: Double, y: Double, data: COpaquePointer? ->
            data?.asStableRef<InteractionState>()?.get()?.secondaryHandler?.invoke(x, y)
            Unit
        }
        connectSignal(gesture, "pressed", this, pressed)
        gtk_widget_add_controller(widget, gesture.reinterpret<GtkEventController>())
    }

    /** Whether a `Modifier.onClick` handler is bound; the inspector checks it before a click. */
    internal val hasClickHandler: Boolean get() = clickHandler != null

    /** Runs the `Modifier.onClick` handler the way a user click on the widget would. */
    internal fun invokeClick() {
        clickHandler?.invoke()
    }

    private fun ensureClickGesture() {
        if (clickGesture != null) return
        val gesture = gtk_gesture_click_new() ?: return
        clickGesture = gesture
        val released = staticCFunction { gesture: COpaquePointer?, _: Int, _: Double, _: Double, data: COpaquePointer? ->
            val handler = data?.asStableRef<InteractionState>()?.get()?.clickHandler
            if (handler != null) {
                // The click is this widget's: an ancestor with its own onClick does not get it too. Claimed
                // on release, not on press, so a drag that starts here still reaches the ancestors.
                gtk_gesture_set_state(gesture?.reinterpret(), GtkEventSequenceState.GTK_EVENT_SEQUENCE_CLAIMED)
                handler()
            }
            Unit
        }
        connectSignal(gesture, "released", this, released)
        gtk_widget_add_controller(widget, gesture.reinterpret<GtkEventController>())
    }

    private fun ensureMotionController() {
        if (motionController != null) return
        val motion = gtk_event_controller_motion_new() ?: return
        motionController = motion
        val enter = staticCFunction { _: COpaquePointer?, x: Double, y: Double, data: COpaquePointer? ->
            data?.asStableRef<InteractionState>()?.get()?.let {
                if (HOVER_DEBUG && it.hoverEnter != null) println("[hover] enter ${it.widget.rawValue} at ${x.toInt()},${y.toInt()}")
                it.hoverEnter?.invoke()
                it.moveHandler?.invoke(x, y)
            }
            Unit
        }
        val moved = staticCFunction { _: COpaquePointer?, x: Double, y: Double, data: COpaquePointer? ->
            data?.asStableRef<InteractionState>()?.get()?.moveHandler?.invoke(x, y)
            Unit
        }
        connectSignal(motion, "motion", this, moved)
        val leave = staticCFunction { _: COpaquePointer?, data: COpaquePointer? ->
            data?.asStableRef<InteractionState>()?.get()?.let {
                if (HOVER_DEBUG && it.hoverExit != null) println("[hover] leave ${it.widget.rawValue}")
                it.hoverExit?.invoke()
            }
            Unit
        }
        connectSignal(motion, "enter", this, enter)
        connectSignal(motion, "leave", this, leave)
        gtk_widget_add_controller(widget, motion)
    }

    private fun bindCursor(name: String?) {
        if (cursorBound && name == cursorName) return
        cursorBound = true
        cursorName = name
        gtk_widget_set_cursor_from_name(widget, name)
    }
}

/**
 * Click handler for any widget (gesture-based, not a Button). With handlers nested, only the innermost
 * one under the pointer runs.
 */
fun Modifier.onClick(handler: () -> Unit): Modifier = with(ClickElement(handler))

/**
 * A press of the secondary (usually right) mouse button on the widget, at `(x, y)` in its
 * coordinates: the usual way to a context menu. Give the same action a key (`Menu`, `Shift+F10`).
 */
fun Modifier.onSecondaryClick(handler: (x: Double, y: Double) -> Unit): Modifier =
    with(SecondaryClickElement(handler))

/** Hover enter/exit handlers for any widget. */
fun Modifier.onHover(
    onEnter: (() -> Unit)? = null,
    onExit: (() -> Unit)? = null,
): Modifier = with(HoverElement(onEnter, onExit))

/** Hears every move of the pointer over the widget, in the widget's coordinates. */
fun Modifier.onPointerMove(handler: (x: Double, y: Double) -> Unit): Modifier = with(PointerMoveElement(handler))

/** Sets the mouse cursor while hovering the widget: `"pointer"`, `"default"`, `"text"`, … */
fun Modifier.cursor(name: String): Modifier = with(CursorElement(name))

/**
 * Scroll wheel and touchpad deltas over the widget: [handler] gets `(dx, dy)` in GTK's units.
 * The event is not consumed, so a surrounding `Scroll` still scrolls.
 */
fun Modifier.onScroll(handler: (dx: Double, dy: Double) -> Unit): Modifier = with(ScrollElement(handler))

/**
 * Pointer drag on the widget. [onUpdate] gets the offset from where the drag started, so a
 * canvas can pan with `offsetX`/`offsetY` against the values it had at [onStart].
 */
fun Modifier.onDrag(
    onUpdate: (offsetX: Double, offsetY: Double) -> Unit,
    onStart: (() -> Unit)? = null,
    onEnd: (() -> Unit)? = null,
): Modifier = with(DragElement(onStart, onUpdate, onEnd))

/** Hand cursor (`"pointer"`) — typical for clickable elements. */
fun Modifier.pointerCursor(): Modifier = cursor("pointer")

/**
 * CSS class the shell runtime looks for when it shapes a bar surface's Wayland input region
 * (`dev.knshell.shell.InputRegion`): a widget carrying `kn-input` is part of the clickable area.
 */
internal const val INPUT_REGION_CLASS: String = "kn-input"

/** `Modifier.inputRegion(…)` — the widget (and therefore this rectangle) accepts pointer input. */
internal data object InputRegionElement : ModifierElement

/**
 * Marks the widget as part of the host surface's clickable area.
 *
 * A layer-shell bar is one surface as wide as the output, so the transparent gaps between its
 * islands would otherwise swallow every click meant for the window behind the bar. The shell
 * runtime punches the surface's input region down to the union of the marked widgets' bounds, so
 * decorating an island with `inputRegion()` is what makes it — and only it — clickable:
 *
 * ```
 * CenterBox(modifier = Modifier.fillWidth(), start = {
 *     Island(Modifier.inputRegion()) { Workspaces() }
 * }, …)
 * ```
 *
 * The mark is inherited by nothing: mark each island (or its container), not the bar root, or the
 * whole bar becomes interactive again. In a plain (non-bar) window it is a no-op.
 */
fun Modifier.inputRegion(): Modifier = with(InputRegionElement)

/** Development aid: `KN_HOVER_DEBUG=1` logs every hover enter and leave, and every popup opening and closing. */
internal val HOVER_DEBUG: Boolean = getenv("KN_HOVER_DEBUG")?.toKString() == "1"
