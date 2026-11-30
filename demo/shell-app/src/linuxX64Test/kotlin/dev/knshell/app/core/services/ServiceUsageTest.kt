package dev.knshell.app.core.services

import dev.knshell.services.ShellService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private class FakeService : ShellService {
    val log = mutableListOf<String>()
    override fun start() { log += "start" }
    override fun stop() { log += "stop" }
}

/** Delayed actions that run only when the test says time has passed. */
private class ManualLater : ServiceUsage.Later {
    val pending = mutableListOf<Pair<Duration, () -> Unit>>()

    override fun run(after: Duration, action: () -> Unit): ServiceUsage.Cancel {
        val entry = after to action
        pending += entry
        return ServiceUsage.Cancel { pending.remove(entry) }
    }

    fun elapse() {
        val due = pending.toList()
        pending.clear()
        due.forEach { it.second() }
    }
}

class ServiceUsageTest {
    private val later = ManualLater()
    private val usage = ServiceUsage(later, grace = 5.seconds)
    private val service = FakeService()

    @Test
    fun theFirstUserStartsAndTheLastStopsAfterTheGrace() {
        val first = usage.acquire(service)
        val second = usage.acquire(service)
        assertEquals(listOf("start"), service.log)
        assertEquals(2, usage.users.value[service])

        first.release()
        second.release()
        assertEquals(listOf("start"), service.log, "it waits for the grace")
        assertEquals(listOf(5.seconds), later.pending.map { it.first })
        assertEquals(null, usage.users.value[service])

        later.elapse()
        assertEquals(listOf("start", "stop"), service.log)
    }

    @Test
    fun aUserWithinTheGraceKeepsItRunning() {
        usage.acquire(service).release()
        val again = usage.acquire(service)
        later.elapse()
        assertEquals(listOf("start"), service.log)

        again.release()
        later.elapse()
        assertEquals(listOf("start", "stop"), service.log)
    }

    @Test
    fun aLeaseIsReleasedOnce() {
        val kept = usage.acquire(service)
        val lease = usage.acquire(service)
        lease.release()
        lease.release()
        assertEquals(1, usage.users.value[service])
        kept.release()
        later.elapse()
        assertEquals(listOf("start", "stop"), service.log)
    }

    @Test
    fun aServiceStartsAgainAfterItStopped() {
        usage.acquire(service).release()
        later.elapse()
        usage.acquire(service)
        assertEquals(listOf("start", "stop", "start"), service.log)
    }
}
