package io.github.ceigt.geolocation.xposed.hooks

import java.util.concurrent.CountDownLatch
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
}
