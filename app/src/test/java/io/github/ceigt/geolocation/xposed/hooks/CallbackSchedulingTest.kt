package io.github.ceigt.geolocation.xposed.hooks

import java.util.concurrent.CountDownLatch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class CallbackSchedulingTest {
    @Test fun independentRegistrationsDoNotWaitOnEachOther() {
        val locks = RegistrationLocks<String>()
        val pool = Executors.newFixedThreadPool(3)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            val held = pool.submit { locks.ordered("a") { started.countDown(); release.await() } }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            val same = pool.submit { locks.ordered("a") { Unit } }
            val other = pool.submit { locks.ordered("b") { Unit } }
            other.get(5, TimeUnit.SECONDS)
            assertFalse(same.isDone)
            release.countDown()
            held.get(5, TimeUnit.SECONDS)
            same.get(5, TimeUnit.SECONDS)
        } finally {
            release.countDown()
            pool.shutdownNow()
        }
    }

    @Test fun errorsAndReentryReleaseTheSlot() {
        val locks = RegistrationLocks<Int>()
        assertThrows(IllegalStateException::class.java) {
            locks.ordered(1) { locks.ordered(1) { error("registration failed") } }
        }
        assertEquals("ok", locks.ordered(1) { "ok" })
        assertEquals("native", locks.ordered(null) { "native" })
    }

    @Test fun idleCadenceHonorsCleanupAndActiveCadence() {
        assertEquals(1_000L, callbackDelay(true, Long.MAX_VALUE))
        assertEquals(10_000L, callbackDelay(false, Long.MAX_VALUE))
        assertEquals(2_500L, callbackDelay(false, 2_500L))
        assertEquals(1_000L, callbackDelay(false, 0L))
    }

    @Test fun rollbackRestoresTheAddSkippedDuringNativeReplacement() {
        val locks = RegistrationLocks<String>()
        val old = Any()
        val pending = Any()
        val guarded = ConcurrentHashMap<String, Any>()
        val installed = mutableMapOf<String, Any>() // handler only
        val queue = ConcurrentLinkedQueue<Runnable>()
        val replacementStarted = CountDownLatch(1)
        val oldAddSkipped = CountDownLatch(1)
        val binder = Executors.newSingleThreadExecutor()
        val key = "listener"
        var links = 0
        fun attach(entry: Any) {
            if (guarded[key] === entry) {
                installed[key] = entry
                links++
            }
        }
        try {
            locks.ordered(key) {
                guarded[key] = old
                queue.add(Runnable { attach(old) })
            }
            val nativeCall = binder.submit {
                locks.ordered(key) {
                    val previous = guarded.put(key, pending)
                    replacementStarted.countDown()
                    check(oldAddSkipped.await(5, TimeUnit.SECONDS))
                    rollbackRegistration(guarded, installed, key, pending, previous,
                        post = { queue.add(it) }, attach = ::attach)
                }
            }
            assertTrue(replacementStarted.await(5, TimeUnit.SECONDS))
            queue.remove().run()
            assertTrue(installed.isEmpty())
            oldAddSkipped.countDown()
            nativeCall.get(5, TimeUnit.SECONDS)
            assertSame(old, guarded[key])
            assertTrue(installed.isEmpty())
            queue.remove().run()
            assertSame(old, installed[key])
            assertEquals(1, links)
        } finally {
            oldAddSkipped.countDown()
            binder.shutdownNow()
        }
    }

    @Test fun rollbackCannotRelinkAnInstalledListenerOrReviveAStaleOne() {
        val previous = Any()
        val rejected = Any()
        val guarded = ConcurrentHashMap<Int, Any>()
        val installed = mutableMapOf<Int, Any>()
        val queue = ArrayDeque<Runnable>()
        fun rollback() {
            rollbackRegistration(guarded, installed, 1, rejected, previous,
                post = { queue.add(it) }, attach = { fail("unexpected relink") })
        }
        guarded[1] = rejected
        installed[1] = previous
        rollback()
        queue.removeFirst().run()
        installed.clear()
        guarded[1] = rejected
        rollback()
        guarded.remove(1)
        queue.removeFirst().run()
        guarded[1] = rejected
        rollback()
        val newest = Any()
        guarded[1] = newest
        queue.removeFirst().run()
        rollback()
        assertSame(newest, guarded[1])
        assertTrue(queue.isEmpty())
    }

    @Test fun callbackTickSurvivesRepeatedReadFailuresWithoutDispatchOrRereading() {
        val next = mutableListOf<Boolean?>()
        val delivered = mutableListOf<Boolean>()
        var reads = 0
        var failures = 0
        repeat(4) {
            runCallbackTick(
                readActive = {
                    when (++reads) {
                        1 -> throw IllegalStateException("temporarily unavailable")
                        2 -> throw NoSuchMethodError()
                        3 -> true
                        else -> false
                    }
                },
                onFailure = { failures++ },
                scheduleNext = { next.add(it) }
            ) { delivered.add(it) }
        }
        assertEquals(4, reads)
        assertEquals(2, failures)
        assertEquals(listOf(null, null, true, false), next)
        assertEquals(listOf(true, false), delivered)
    }

    @Test fun cleanupRetryDoesNotForceASecondBySecondIdleScan() {
        val expired = SystemDeliveryBudget(0, 1_000, 5_000, 10)
        val cleanupAfter = 65_000L
        fun idleDelay(now: Long, other: Long = Long.MAX_VALUE): Long {
            val deadline = cleanupRemaining(now, expired.remainingMillis(now), cleanupAfter)
            return callbackDelay(false, minOf(deadline, other))
        }
        assertEquals(10_000L, idleDelay(5_000L))
        assertEquals(3_000L, idleDelay(5_000L, 3_000L))
        assertEquals(2_500L, idleDelay(62_500L))
        assertEquals(1_000L, idleDelay(65_000L))
    }
}
