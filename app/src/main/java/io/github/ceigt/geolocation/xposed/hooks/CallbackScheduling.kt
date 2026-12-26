package io.github.ceigt.geolocation.xposed.hooks

import java.util.concurrent.ConcurrentMap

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

/** Registration is provisional during the native call. A previously successful
 * add can reach the handler during that interval and skip installation. Recheck
 * on the handler after rollback, even if the prior add was already posted.
 */
internal fun <K : Any, V : Any> rollbackRegistration(
    guarded: ConcurrentMap<K, V>,
    installed: Map<K, V>,
    key: K,
    rejected: V,
    previous: V?,
    post: (Runnable) -> Unit,
    attach: (V) -> Unit
) {
    if (previous == null) {
        guarded.remove(key, rejected)
    } else if (guarded.replace(key, rejected, previous)) {
        post(Runnable {
            // Read the handler-owned map only here. A later unregister or
            // replacement must win, and a healthy registration needs no relink.
            if (guarded[key] === previous && installed[key] !== previous) attach(previous)
        })
    }
}

/** Read preferences once for scheduling. A failed read skips dispatch and
 * requests a short retry without assuming the module is active or inactive.
 */
internal inline fun runCallbackTick(
    readActive: () -> Boolean,
    onFailure: (Throwable) -> Unit,
    scheduleNext: (Boolean?) -> Unit,
    dispatch: (Boolean) -> Unit
) {
    var mode: Boolean? = null
    isolateHook(onFailure) {
        val playing = readActive()
        mode = playing
        dispatch(playing)
    }
    scheduleNext(mode)
}

/** An expired registration awaiting cleanup cannot be retried before its backoff ends. */
internal fun cleanupRemaining(now: Long, remaining: Long, cleanupAfter: Long): Long =
    maxOf(remaining, cleanupAfter - now)

// Keep a slow fallback for missed preference notifications. Never postpone a
// finite request deadline beyond the previous one-second cleanup cadence.
internal fun callbackDelay(active: Boolean, remaining: Long): Long =
    if (active) 1_000L else remaining.coerceIn(1_000L, 10_000L)
