// Processor service: load, clock and temperature.

package dev.knshell.services

import dev.knshell.core.CpuListener
import dev.knshell.core.CpuStats
import dev.knshell.core.subscribeCpu

/**
 * Load of the processor and of each logical processor, clock and temperature. A value the machine
 * does not report is `null`.
 */
class CpuService : SampledService<CpuStats>() {

    override fun subscribe(onSample: (CpuStats) -> Unit): Subscription {
        val listener = object : CpuListener {
            override fun onCpu(stats: CpuStats) = onSample(stats)
        }
        return Subscription(listener, subscribeCpu(listener))
    }
}
