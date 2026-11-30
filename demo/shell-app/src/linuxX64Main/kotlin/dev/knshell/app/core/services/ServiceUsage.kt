package dev.knshell.app.core.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import dev.knshell.services.ShellService
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Who uses which service. A service starts with its first user and stops [grace] after its last one
 * has gone, so a bar that is reopened, or a widget that the config moves, keeps its service running.
 *
 * Call [acquire] and [Lease.release] on the GTK main thread only; [later] must run its actions there
 * as well. [users] may be read from any thread.
 */
class ServiceUsage(private val later: Later, private val grace: Duration = DEFAULT_GRACE) {

    /** Runs an action after a delay, unless it is cancelled first. */
    fun interface Later {
        fun run(after: Duration, action: () -> Unit): Cancel
    }

    fun interface Cancel {
        fun cancel()
    }

    /** One use of a service; [release] ends it, and a second call does nothing. */
    class Lease internal constructor(private val onRelease: () -> Unit) {
        private var released = false

        fun release() {
            if (released) return
            released = true
            onRelease()
        }
    }

    private val counts = MutableStateFlow<Map<ShellService, Int>>(emptyMap())
    private val stopping = HashMap<ShellService, Cancel>()

    /** How many users each service has now; a service without users is left out. */
    val users: StateFlow<Map<ShellService, Int>> = counts.asStateFlow()

    /** Uses [service] until the lease is released; the first user starts it. */
    fun acquire(service: ShellService): Lease {
        // A service that waits for its stop is still running: the new user only cancels the stop.
        val stillRunning = stopping.remove(service)?.cancel() != null
        val before = counts.value[service] ?: 0
        counts.value += service to before + 1
        if (before == 0 && !stillRunning) service.start()
        return Lease { release(service) }
    }

    private fun release(service: ShellService) {
        val left = (counts.value[service] ?: return) - 1
        if (left > 0) {
            counts.value += service to left
            return
        }
        counts.value -= service
        stopping[service] = later.run(grace) {
            stopping.remove(service)
            service.stop()
        }
    }

    companion object {
        val DEFAULT_GRACE: Duration = 5.seconds

        /** Usage whose delayed stops run in [scope], which must be the GTK main-thread scope. */
        fun on(scope: CoroutineScope, grace: Duration = DEFAULT_GRACE) = ServiceUsage(
            later = { after, action ->
                val job = scope.launch {
                    delay(after)
                    action()
                }
                Cancel { job.cancel() }
            },
            grace = grace,
        )
    }
}

/** Uses [services] while this composable is in the composition. */
@Composable
fun UseServices(usage: ServiceUsage, services: List<ShellService>) {
    if (services.isEmpty()) return
    DisposableEffect(usage, services) {
        val leases = services.map(usage::acquire)
        onDispose { leases.forEach(ServiceUsage.Lease::release) }
    }
}
