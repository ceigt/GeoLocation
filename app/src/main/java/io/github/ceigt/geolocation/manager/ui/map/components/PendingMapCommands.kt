package io.github.ceigt.geolocation.manager.ui.map.components

internal enum class MapCommand { CENTER, SELECTION, DEVICE, SEARCH, ADDRESS }

/** Keep only the latest intent of each kind while loading, in last-write order. */
internal class PendingMapCommands {
    private val commands = linkedMapOf<MapCommand, String>()

    fun put(command: MapCommand, script: String) {
        commands.remove(command)
        commands[command] = script
    }

    fun drain(): List<String> = commands.values.toList().also { clear() }

    fun cancelRequests() {
        commands.remove(MapCommand.SEARCH)
        commands.remove(MapCommand.ADDRESS)
    }

    fun clear() = commands.clear()
}
