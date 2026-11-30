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
abstract class SampledService<T : Any> internal constructor() : RustService() {

    private val latest = MutableStateFlow<T?>(null)
    private val samples = MutableStateFlow<List<T>>(emptyList())

    /** The latest sample; `null` until the first one arrives. */
    val state: StateFlow<T?> = latest.asStateFlow()

    /** Up to [HISTORY_SIZE] samples, the oldest first and [state] last. */
    val history: StateFlow<List<T>> = samples.asStateFlow()

    override fun subscribe(): Subscription = subscribe(::publish)

    /** Subscribes [onSample] to the backend. */
    internal abstract fun subscribe(onSample: (T) -> Unit): Subscription

    private fun publish(sample: T) {
        samples.update { (it + sample).takeLast(HISTORY_SIZE) }
        latest.value = sample
    }

    companion object {
        /** How many samples [history] holds: a minute of them. */
        const val HISTORY_SIZE: Int = 60
    }
}
