// Graphics card service: every card of the machine.

package dev.knshell.services

import dev.knshell.core.GpuListener
import dev.knshell.core.GpuStats
import dev.knshell.core.subscribeGpus

/**
 * Every NVIDIA, AMD and Intel card, ordered by PCI address; the list is empty on a machine without
 * one. What a card or its driver does not report is `null`, and a card that is powered down is
 * listed as suspended without readings.
 *
 * The load of an Intel card needs the right to read performance counters: `CAP_PERFMON`, or
 * `kernel.perf_event_paranoid` at 0 or lower.
 */
class GpuService : SampledService<List<GpuStats>>() {

    override fun subscribe(onSample: (List<GpuStats>) -> Unit): Subscription {
        val listener = object : GpuListener {
            override fun onGpus(gpus: List<GpuStats>) = onSample(gpus)
        }
        return Subscription(listener, subscribeGpus(listener))
    }
}
