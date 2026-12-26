package io.github.ceigt.geolocation.manager.ui.map

internal data class MapRequest<T>(val id: Int, val value: T)

/** Main thread only. SDK callbacks can arrive after timeout or after a repeated query. */
internal class RequestSlot<T> {
    private var sequence = 0
    private var current: MapRequest<T>? = null
    fun start(value: T) = MapRequest(++sequence, value).also { current = it }
    fun matches(id: Int, value: T) = current?.let { it.id == id && it.value == value } == true
    fun finish(id: Int, value: T): Boolean {
        if (!matches(id, value)) return false
        clear()
        return true
    }
    fun clear() { current = null }
}

internal fun addressFresh(resolvedAt: Long?, now: Long) =
    resolvedAt != null && now - resolvedAt in 0L until 120_000L
