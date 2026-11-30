// The base of the services that sample the machine: the latest reading and a short history of it.

package dev.knshell.services

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A service that receives a sample [T] once per second and keeps the last [HISTORY_SIZE] of them,
 * so a chart that has just been opened has something to show.
 */
abstract class SampledService<T : Any> internal constructor() : ShellService {

    private val latest = MutableStateFlow<T?>(null)
    private val samples = MutableStateFlow<List<T>>(emptyList())

    /** The latest sample; `null` until the first one arrives. */
    val state: StateFlow<T?> = latest.asStateFlow()

    /** Up to [HISTORY_SIZE] samples, the oldest first and [state] last. */
    val history: StateFlow<List<T>> = samples.asStateFlow()

    private var started = false

    /** The UniFFI callback, kept alive for the lifetime of the process. */
    private var listener: Any? = null

    override fun start() {
        if (started) return
        started = true
        listener = subscribe(::publish)
    }

    /** Subscribes [onSample] to the backend and returns the callback object that was registered. */
    internal abstract fun subscribe(onSample: (T) -> Unit): Any

    private fun publish(sample: T) {
        samples.update { (it + sample).takeLast(HISTORY_SIZE) }
        latest.value = sample
    }

    companion object {
        /** How many samples [history] holds: a minute of them. */
        const val HISTORY_SIZE: Int = 60
    }
}
