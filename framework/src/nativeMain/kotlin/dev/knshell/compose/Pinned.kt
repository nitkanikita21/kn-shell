// ---------------------------------------------------------------------------
// Kotlin objects handed to GTK as the user data of its callbacks. A `StableRef` pins its object, and
// all it refers to, until it is disposed: the garbage collector never takes it on its own. So every
// one is given to GTK together with the way to let go of it, and GTK does when it drops the callback,
// which is when the widget or controller that holds it is destroyed.
// ---------------------------------------------------------------------------

@file:OptIn(ExperimentalForeignApi::class)

package dev.knshell.compose

import kn.gtk.GClosure
import kn.gtk.g_signal_connect_data
import kn.gtk.g_timeout_add_full
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointed
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.staticCFunction

/**
 * [owner] as the user data of a GTK callback that takes a destroy notify; [releasePinned] has to be
 * that notify, else [owner] stays for the life of the process.
 */
fun pinned(owner: Any): COpaquePointer = StableRef.create(owner).asCPointer()

/** The `GDestroyNotify` of [pinned] data. */
val releasePinned: CPointer<kotlinx.cinterop.CFunction<(COpaquePointer?) -> Unit>> =
    staticCFunction { data: COpaquePointer? ->
        data?.asStableRef<Any>()?.dispose()
        Unit
    }

private val releaseWithClosure = staticCFunction { data: COpaquePointer?, _: CPointer<GClosure>? ->
    data?.asStableRef<Any>()?.dispose()
    Unit
}

/**
 * Connects [handler], a `staticCFunction` of the shape [signal] asks for, to [instance]. Its user
 * data is [owner], held for exactly as long as the connection is.
 */
internal fun connectSignal(instance: CPointer<out CPointed>, signal: String, owner: Any, handler: CPointer<out CPointed>) {
    g_signal_connect_data(
        instance = instance.reinterpret(),
        detailed_signal = signal,
        c_handler = handler.reinterpret(),
        data = pinned(owner),
        destroy_data = releaseWithClosure.reinterpret(),
        connect_flags = 0u,
    )
}

/**
 * Calls [function] with [owner] as its user data every [intervalMs], for as long as it asks to be
 * called again; [owner] is held until then, or until the source is removed.
 *
 * @return the id of the source.
 */
internal fun addTimeout(intervalMs: UInt, owner: Any, function: CPointer<out CPointed>): UInt =
    g_timeout_add_full(
        priority = 0,
        interval = intervalMs,
        function = function.reinterpret(),
        data = pinned(owner),
        notify = releasePinned.reinterpret(),
    )
