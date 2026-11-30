// Disk service: space of the filesystems and throughput of the disks.

package dev.knshell.services

import dev.knshell.core.DiskListener
import dev.knshell.core.DiskStats
import dev.knshell.core.subscribeDisks

/**
 * One entry per block device that has a mounted filesystem, refreshed every ten seconds, and the
 * read and write rates of the physical disks.
 */
class DisksService : SampledService<DiskStats>() {

    override fun subscribe(onSample: (DiskStats) -> Unit): Subscription {
        val listener = object : DiskListener {
            override fun onDisks(stats: DiskStats) = onSample(stats)
        }
        return Subscription(listener, subscribeDisks(listener))
    }
}
