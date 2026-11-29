@file:OptIn(
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlin.native.runtime.NativeRuntimeApi::class,
    kotlin.experimental.ExperimentalNativeApi::class,
)

package dev.knshell.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import dev.knshell.shell.Popover
import dev.knshell.shell.PopoverController
import dev.knshell.shell.Popup
import dev.knshell.shell.ShellRuntime
import kn.gtk.GtkOrientation
import kn.gtk.g_main_context_iteration
import kn.gtk.gtk_box_new
import kn.gtk.gtk_init_check
import kn.gtk.gtk_window_destroy
import kn.gtk.gtk_window_new
import kn.gtk.gtk_window_present
import kn.gtk.gtk_window_set_child
import kotlinx.cinterop.reinterpret
import platform.posix.usleep
import kotlin.native.ref.WeakReference
import kotlin.native.runtime.GC
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a handler of a widget holds on to; alive as long as anything can still call it. */
private class Marker {
    fun use() = Unit
}

/**
 * A widget that left the screen is gone for good: its node, its wiring and whatever its handlers
 * captured can be collected. A shell runs for days, adding and removing widgets all the time.
 *
 * Requires a display connection, like [LayoutProbeTest].
 */
class NodeReleaseGraphicsTest {

    @BeforeTest
    fun initGtk() {
        check(gtk_init_check() != 0) { "NodeReleaseGraphicsTest needs a display connection" }
    }

    @Test
    fun `a label leaves nothing behind`() = released { Label("x") }

    @Test
    fun `buttons leave nothing behind`() = released { marker ->
        Button("x") { marker.use() }
        Button(onClick = { marker.use() }) { Label("x") }
    }

    @Test
    fun `pointer handlers leave nothing behind`() = released { marker ->
        Box(
            Modifier
                .onClick { marker.use() }
                .onHover(onEnter = { marker.use() })
                .onPointerMove { _, _ -> marker.use() }
                .onScroll { _, _ -> marker.use() }
                .onDrag(onUpdate = { _, _ -> marker.use() }),
        )
    }

    @Test
    fun `key and focus handlers leave nothing behind`() = released { marker ->
        val requester = remember { FocusRequester() }
        Box(
            Modifier
                .onKey {
                    marker.use()
                    false
                }
                .onFocusChange { marker.use() }
                .focusRequester(requester),
        )
        FocusScope(onTabOut = { marker.use() }) { Label("x") }
    }

    @Test
    fun `input widgets leave nothing behind`() = released { marker ->
        Entry("x") { marker.use() }
        Switch(true) { marker.use() }
        DropDown(listOf("a", "b"), 0) { marker.use() }
        Slider(1f) { marker.use() }
    }

    @Test
    fun `drawn widgets leave nothing behind`() = released { marker ->
        Canvas(10, 10) { _, _, _ -> marker.use() }
        ShaderCanvas(10, 10, "void main() {}", animated = false)
        PixelImage(emptyList(), 10, 10)
        PanZoom { Box(Modifier.onClick { marker.use() }) }
    }

    @Test
    fun `an animated size leaves nothing behind`() = released { marker ->
        Box(Modifier.animatedWidth(100).onClick { marker.use() }) { Label("x") }
    }

    @Test
    fun `an open popup leaves nothing behind`() = released { marker ->
        Popup(
            open = true,
            onDismiss = { marker.use() },
            content = { Box(Modifier.onClick { marker.use() }) { Label("inside") } },
            anchor = { Label("anchor") },
        )
    }

    @Test
    fun `a shown popover leaves nothing behind`() {
        val controllers = mutableListOf<PopoverController>()
        released(shown = { controllers.removeLast().open() }) { marker ->
            val controller = remember { PopoverController().also { controllers += it } }
            Popover(
                controller = controller,
                content = { Box(Modifier.onClick { marker.use() }) { Label("inside") } },
                anchor = { Label("anchor") },
            )
        }
    }

    /**
     * Shows [content] in a window and takes it away again, a few times over, and asks that no marker,
     * no node and no wiring of a node outlives it.
     */
    private fun released(shown: () -> Unit = {}, content: @Composable (Marker) -> Unit) {
        val markers = mutableListOf<WeakReference<Marker>>()
        val nodes = mutableListOf<WeakReference<Any>>()
        val wiring = mutableListOf<WeakReference<Any>>()
        repeat(ROUNDS) { once(shown, content, markers, nodes, wiring) }
        pump()
        GC.collect()
        GC.collect()
        assertEquals(
            Triple(0, 0, 0),
            Triple(
                // The Compose runtime keeps the composable lambda it was handed last, also by a
                // composable of a few lines without any GTK: only what piles up counts.
                markers.dropLast(1).count { it.value != null },
                nodes.count { it.value != null },
                wiring.count { it.value != null },
            ),
            "captured state, nodes and wiring still alive",
        )
    }

    private fun once(
        shown: () -> Unit,
        content: @Composable (Marker) -> Unit,
        markers: MutableList<WeakReference<Marker>>,
        nodes: MutableList<WeakReference<Any>>,
        wiring: MutableList<WeakReference<Any>>,
    ) {
        val window = gtk_window_new()!!
        val box = gtk_box_new(GtkOrientation.GTK_ORIENTATION_VERTICAL, 0)!!
        gtk_window_set_child(window.reinterpret(), box)
        val marker = Marker()
        markers += WeakReference(marker)
        val mounted = ShellRuntime.instance().mountCompose(box) { content(marker) }
        gtk_window_present(window.reinterpret())
        pump()
        shown()
        pump()
        fun walk(node: GtkNode) {
            nodes += WeakReference<Any>(node)
            wiring += WeakReference<Any>(node.inlineStyle.interaction)
            wiring += WeakReference<Any>(node.inlineStyle.input)
            node.inspectableChildren.forEach(::walk)
        }
        mounted.root.children.forEach(::walk)
        mounted.composition.dispose()
        pump()
        gtk_window_destroy(window.reinterpret())
        pump()
    }

    /** Lets GTK and what was posted to its main loop run for a moment. */
    private fun pump() {
        repeat(PUMPS) {
            Snapshot.sendApplyNotifications()
            while (g_main_context_iteration(null, 0) != 0) Unit
            usleep(2_000u)
        }
    }

    private companion object {
        const val ROUNDS = 5
        const val PUMPS = 40
    }
}
