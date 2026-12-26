package io.github.ceigt.geolocation.manager.control

import io.github.ceigt.geolocation.manager.SettingsWriter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ControlQueueTest {
    @Test fun suspendedStartFinishesBeforeTheNextCommand() = runBlocking {
        val writer = SettingsWriter { throw it }
        val events = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        writer.enqueueControl({ true }, { events.add("start finished") }) {
            gate.await()
            events.add("start")
        }
        writer.enqueueControl({ true }, { events.add("stop finished") }) { events.add("stop") }
        writer.close()
        gate.complete(Unit)
        writer.join()
        assertEquals(listOf("start", "start finished", "stop", "stop finished"), events)
    }

    @Test fun optOutBeforeExecutionSkipsTheQueuedCommandButFinishesDelivery() = runBlocking {
        val writer = SettingsWriter { throw it }
        val gate = CompletableDeferred<Unit>()
        var enabled = true
        var calls = 0
        var finishes = 0
        writer.enqueue { gate.await() }
        writer.enqueueControl({ enabled }, { finishes++ }) { calls++ }
        enabled = false
        gate.complete(Unit)
        writer.close()
        writer.join()
        assertEquals(0, calls)
        assertEquals(1, finishes)
    }

    @Test fun failureAndRejectionEachReleaseTheirResultExactlyOnce() = runBlocking {
        val failures = mutableListOf<Exception>()
        val writer = SettingsWriter { failures.add(it) }
        val finished = mutableListOf<Int>()
        writer.enqueueControl({ true }, { finished.add(1) }) { error("write failed") }
        writer.enqueueControl({ error("read failed") }, { finished.add(2) }) { error("unreachable") }
        writer.enqueueControl({ true }, { finished.add(3) }) { Unit }
        writer.close()
        writer.join()
        writer.enqueueControl({ true }, { finished.add(4) }) { error("unreachable") }
        assertEquals(listOf(1, 2, 3, 4), finished)
        assertEquals(3, failures.size)
    }
}
