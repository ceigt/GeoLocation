package io.github.ceigt.geolocation.manager

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

/** A failed write must not cancel subsequent saves or reverse their order. */
internal class SettingsWriter(private val onFailure: (Exception) -> Unit) {
    // A non-point command seals the preceding batch, preserving order across start and stop.
    private class PointBatch(var latest: suspend () -> Unit)
    private var tail: PointBatch? = null
    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val worker = workerScope.launch {
        for (operation in queue) {
            try { operation() }
            catch (cancelled: CancellationException) {
                if (!currentCoroutineContext().isActive) throw cancelled
                onFailure(IllegalStateException("Setting write was cancelled", cancelled))
            }
            catch (error: Exception) { onFailure(error) }
        }
    }
    init {
        worker.invokeOnCompletion { workerScope.cancel() }
    }
    @Synchronized fun enqueuePoint(operation: suspend () -> Unit): Boolean {
        tail?.let { it.latest = operation; return true }
        val batch = PointBatch(operation)
        tail = batch
        val accepted = offer {
            val write = synchronized(this@SettingsWriter) {
                if (tail === batch) tail = null
                batch.latest
            }
            write()
        }
        if (!accepted) tail = null
        return accepted
    }

    @Synchronized fun enqueue(operation: suspend () -> Unit): Boolean {
        tail = null
        return offer(operation)
    }

    private fun offer(operation: suspend () -> Unit): Boolean {
        val accepted = queue.trySend(operation).isSuccess
        if (!accepted) onFailure(IllegalStateException("Settings queue unavailable"))
        return accepted
    }
    @Synchronized fun close() { tail = null; queue.close() }
    suspend fun join() {
        worker.join()
        workerScope.cancel()
    }
}
