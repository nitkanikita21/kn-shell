package dev.knshell.services

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SampledServiceTest {

    private class Fake : SampledService<Int>() {
        var subscriptions = 0
        lateinit var send: (Int) -> Unit

        override fun subscribe(onSample: (Int) -> Unit): Any {
            subscriptions++
            send = onSample
            return onSample
        }
    }

    @Test
    fun hasNothingBeforeTheFirstSample() {
        val service = Fake().apply { start() }
        assertNull(service.state.value)
        assertEquals(emptyList(), service.history.value)
    }

    @Test
    fun keepsTheLatestSampleAndTheOnesBeforeIt() {
        val service = Fake().apply { start() }
        service.send(1)
        service.send(1)
        service.send(2)
        assertEquals(2, service.state.value)
        assertEquals(listOf(1, 1, 2), service.history.value)
    }

    @Test
    fun forgetsTheOldestSamples() {
        val service = Fake().apply { start() }
        repeat(SampledService.HISTORY_SIZE + 5) { service.send(it) }
        assertEquals((5 until SampledService.HISTORY_SIZE + 5).toList(), service.history.value)
    }

    @Test
    fun subscribesOnce() {
        val service = Fake()
        service.start()
        service.start()
        assertEquals(1, service.subscriptions)
    }
}
