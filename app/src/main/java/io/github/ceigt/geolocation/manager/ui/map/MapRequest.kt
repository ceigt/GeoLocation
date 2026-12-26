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

/** Only an accepted address may bias the next search. A stopped WebView can still reply. */
internal class AddressRequests<T> {
    private val slot = RequestSlot<T>()
    var city: String = ""
        private set

    fun start(point: T): MapRequest<T> {
        city = ""
        return slot.start(point)
    }

    fun matches(id: Int, point: T) = slot.matches(id, point)

    fun finish(id: Int, point: T, acceptedCity: String = ""): Boolean {
        if (!slot.finish(id, point)) return false
        city = acceptedCity.trim().take(128)
        return true
    }

    fun cancelPending() = slot.clear()

    fun clear() {
        cancelPending()
        city = ""
    }
}
