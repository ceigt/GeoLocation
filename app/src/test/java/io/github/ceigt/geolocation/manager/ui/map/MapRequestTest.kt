package io.github.ceigt.geolocation.manager.ui.map

import org.junit.Assert.*
import org.junit.Test

class MapRequestTest {
    @Test fun retryRejectsOldAndDuplicateResponses() {
        val slot = RequestSlot<String>()
        val first = slot.start("park")
        val second = slot.start("park")
        assertFalse(slot.finish(first.id, first.value))
        assertFalse(slot.finish(second.id, "other"))
        assertTrue(slot.finish(second.id, second.value))
        assertFalse(slot.finish(second.id, second.value))
    }

    @Test fun stopInvalidatesInFlightWorkAcrossResume() {
        val slot = RequestSlot<Int>()
        val before = slot.start(2)
        slot.clear()
        assertFalse(slot.matches(before.id, 2))
        assertNotEquals(before.id, slot.start(2).id)
    }

    @Test fun addressesExpireAndRejectClockReversal() {
        assertFalse(addressFresh(null, 1))
        assertTrue(addressFresh(5L, 120_004L))
        assertFalse(addressFresh(5L, 120_005L))
        assertFalse(addressFresh(5L, 4L))
    }
}
