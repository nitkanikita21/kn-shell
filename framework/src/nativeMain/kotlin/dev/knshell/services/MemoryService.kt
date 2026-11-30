// Memory service: RAM and swap.

package dev.knshell.services

import dev.knshell.core.MemoryListener
import dev.knshell.core.MemoryStats
import dev.knshell.core.subscribeMemory

/**
 * Use of RAM and swap in bytes.
 */
class MemoryService : SampledService<MemoryStats>() {

    override fun subscribe(onSample: (MemoryStats) -> Unit): Subscription {
        val listener = object : MemoryListener {
            override fun onMemory(stats: MemoryStats) = onSample(stats)
        }
        return Subscription(listener, subscribeMemory(listener))
    }
}
