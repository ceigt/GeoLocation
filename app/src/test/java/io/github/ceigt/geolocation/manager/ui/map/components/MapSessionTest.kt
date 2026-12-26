package io.github.ceigt.geolocation.manager.ui.map.components

import org.junit.Assert.*
import org.junit.Test

class MapSessionTest {
    @Test fun lateClicksDoNotCrossAPause() {
        val gate = MapInteractionGate()
        val previous = gate.ticket()
        gate.pause()
        val hidden = gate.ticket()
        assertFalse(gate.accepts(previous))
        gate.resume()
        assertFalse(gate.accepts(previous))
        assertFalse(gate.accepts(hidden))
        assertTrue(gate.accepts(gate.ticket()))
    }

    @Test fun redundantResumeDoesNotDropActiveCallbacks() {
        val gate = MapInteractionGate()
        val current = gate.ticket()
        gate.resume()
        assertTrue(gate.accepts(current))
    }

    @Test fun onlyLatestCommandsSurvivePageLoad() {
        val queue = PendingMapCommands()
        repeat(500) { queue.put(MapCommand.SELECTION, it.toString()) }
        queue.put(MapCommand.CENTER, "pan")
        queue.put(MapCommand.SELECTION, "clear")
        assertEquals(listOf("pan", "clear"), queue.drain())
        assertTrue(queue.drain().isEmpty())
    }

    @Test fun destroyForgetsAllQueuedCommands() {
        val queue = PendingMapCommands()
        MapCommand.entries.forEach { queue.put(it, it.name) }
        queue.clear()
        assertTrue(queue.drain().isEmpty())
    }
}
