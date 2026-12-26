package io.github.ceigt.geolocation.xposed.hooks

/** Retain a private monitor only while a registration or its cleanup is in flight.
 * Keep operations on the same Binder ordered without serializing unrelated callers.
 */
internal class RegistrationLocks<K : Any> {
    private class Slot(var users: Int = 0)
    private val slots = HashMap<K, Slot>()

    fun <R> ordered(token: K?, action: () -> R): R {
        if (token == null) return action()
        val slot = synchronized(slots) {
            slots.getOrPut(token) { Slot() }.also { it.users++ }
        }
        try {
            return synchronized(slot) { action() }
        } finally {
            synchronized(slots) {
                slot.users--
                if (slot.users == 0) slots.remove(token)
            }
        }
    }
}

// Keep a slow fallback for missed preference notifications. Never postpone a
// finite request deadline beyond the previous one-second cleanup cadence.
internal fun callbackDelay(active: Boolean, remaining: Long): Long =
    if (active) 1_000L else remaining.coerceIn(1_000L, 10_000L)
