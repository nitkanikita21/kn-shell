// The monitors of the display: a list that follows plugging and unplugging.

@file:OptIn(ExperimentalForeignApi::class)

package dev.knshell.shell

import dev.knshell.compose.connectSignal
import kn.gtk.GListModel
import kn.gtk.GdkMonitor
import kn.gtk.GdkRectangle
import kn.gtk.g_list_model_get_item
import kn.gtk.g_list_model_get_n_items
import kn.gtk.g_object_unref
import kn.gtk.gdk_display_get_default
import kn.gtk.gdk_display_get_monitors
import kn.gtk.gdk_monitor_get_connector
import kn.gtk.gdk_monitor_get_description
import kn.gtk.gdk_monitor_get_geometry
import kn.gtk.gdk_monitor_get_scale_factor
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A monitor of the display. [connector] names it, as the compositor does (`DP-1`, `eDP-1`), and is
 * what a bar asks for in [BarWindowSpec.output]. The geometry is in logical pixels.
 */
data class Monitor(
    val connector: String,
    val description: String?,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val scale: Int,
)

/** Keeps [monitors] in line with the display's list; created once GTK runs, used on its main thread. */
internal class MonitorWatch {
    private val model: CPointer<GListModel>? =
        gdk_display_get_default()?.let { gdk_display_get_monitors(it) }

    private val mutable = MutableStateFlow(read())

    val monitors: StateFlow<List<Monitor>> = mutable.asStateFlow()

    init {
        if (model != null) {
            // (GListModel*, position, removed, added, user data)
            val changed = staticCFunction { _: COpaquePointer?, _: UInt, _: UInt, _: UInt, data: COpaquePointer? ->
                data?.asStableRef<MonitorWatch>()?.get()?.refresh()
                Unit
            }
            connectSignal(model, "items-changed", this, changed)
        }
    }

    private fun refresh() {
        val now = read()
        if (now == mutable.value) return
        println("[shell] monitors: " + now.joinToString { "${it.connector} ${it.width}x${it.height}" }.ifEmpty { "none" })
        mutable.value = now
    }

    /** The GDK monitor named [connector], or null when there is none. */
    fun find(connector: String): CPointer<GdkMonitor>? {
        val list = model ?: return null
        for (index in 0u until g_list_model_get_n_items(list)) {
            val item = g_list_model_get_item(list, index)?.reinterpret<GdkMonitor>() ?: continue
            // get_item returns a new reference; the list keeps the monitor alive.
            g_object_unref(item)
            if (connectorOf(item, index) == connector) return item
        }
        return null
    }

    private fun read(): List<Monitor> {
        val list = model ?: return emptyList()
        return (0u until g_list_model_get_n_items(list)).mapNotNull { index ->
            val item = g_list_model_get_item(list, index)?.reinterpret<GdkMonitor>() ?: return@mapNotNull null
            try {
                memScoped {
                    val area = alloc<GdkRectangle>()
                    gdk_monitor_get_geometry(item, area.ptr)
                    Monitor(
                        connector = connectorOf(item, index),
                        description = gdk_monitor_get_description(item)?.toKString(),
                        x = area.x,
                        y = area.y,
                        width = area.width,
                        height = area.height,
                        scale = gdk_monitor_get_scale_factor(item),
                    )
                }
            } finally {
                g_object_unref(item)
            }
        }
    }

    /** The connector, or `monitor-<index>` when the backend does not report one. */
    private fun connectorOf(monitor: CPointer<GdkMonitor>, index: UInt): String =
        gdk_monitor_get_connector(monitor)?.toKString()?.takeIf { it.isNotEmpty() } ?: "monitor-$index"
}
