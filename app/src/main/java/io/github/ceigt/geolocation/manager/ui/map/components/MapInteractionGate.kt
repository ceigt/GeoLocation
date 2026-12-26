package io.github.ceigt.geolocation.manager.ui.map.components

/** Events cross from the JavaScript thread to the main thread. A new foreground
 * session must not accept clicks or search results queued before the pause.
 */
internal class MapInteractionGate {
    @Volatile private var session: Any? = Any()

    fun ticket(): Any? = session
    fun accepts(ticket: Any?): Boolean = ticket != null && ticket === session
    fun pause() { session = null }
    fun resume() { if (session == null) session = Any() }
}
