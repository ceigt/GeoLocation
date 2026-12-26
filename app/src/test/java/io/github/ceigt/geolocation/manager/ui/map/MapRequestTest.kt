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

    @Test fun olderAddressCannotChangeSearchCity() {
        val addresses = AddressRequests<Int>()
        val a = addresses.start(1)
        val b = addresses.start(2)
        assertTrue(addresses.finish(b.id, 2, " City B "))
        assertFalse(addresses.finish(a.id, 1, "City A"))
        assertEquals("City B", addresses.city)
        addresses.cancelPending()
        assertEquals("City B", addresses.city)
        addresses.clear()
        assertEquals("", addresses.city)
    }

    @Test fun pendingTimeoutAndClearDoNotReuseEarlierCities() {
        val addresses = AddressRequests<Int>()
        val accepted = addresses.start(1)
        addresses.finish(accepted.id, 1, "City A")
        val timeout = addresses.start(2)
        assertEquals("", addresses.city)
        assertTrue(addresses.finish(timeout.id, 2))
        assertFalse(addresses.finish(timeout.id, 2, "City B"))
        val cleared = addresses.start(3)
        addresses.clear()
        assertFalse(addresses.finish(cleared.id, 3, "City C"))
        assertEquals("", addresses.city)
    }
}
