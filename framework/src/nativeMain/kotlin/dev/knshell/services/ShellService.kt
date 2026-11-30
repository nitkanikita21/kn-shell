// The `ShellService` supertype implemented by every service object, and the base of those the
// Rust core feeds.

package dev.knshell.services

import dev.knshell.core.unsubscribe

/**
 * A service with a lifetime: [start] begins its work, [stop] ends it, and both are idempotent. A
 * stopped service keeps its last state and can be started again.
 */
interface ShellService {
    /** Starts the service; does nothing when it runs. */
    fun start()

    /** Stops the service; does nothing when it does not run. */
    fun stop()
}

/** What a service subscribed to: the callback, kept alive while it is registered, and how to end it. */
class Subscription internal constructor(private val listener: Any, private val cancel: () -> Unit) {
    /** A subscription to the Rust core, ended by the [id] its `subscribe*` call returned. */
    internal constructor(listener: Any, id: ULong) : this(listener, { unsubscribe(id) })

    internal fun end() = cancel()
}

/**
 * A service fed by the Rust core. [start] subscribes to it, [stop] unsubscribes; a backend thread
 * that is left without subscribers stops sampling the machine until the next one.
 */
abstract class RustService internal constructor() : ShellService {

    private var subscription: Subscription? = null

    /** Whether the service is subscribed now. */
    val isRunning: Boolean get() = subscription != null

    final override fun start() {
        if (subscription == null) subscription = subscribe()
    }

    final override fun stop() {
        val running = subscription ?: return
        subscription = null
        running.end()
    }

    /** Subscribes to the backend; called by [start]. */
    internal abstract fun subscribe(): Subscription
}
