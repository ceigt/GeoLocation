package io.github.ceigt.geolocation.data

import io.github.ceigt.geolocation.data.model.FavoriteLocation
import io.github.ceigt.geolocation.data.model.LastClickedLocation
import org.json.JSONArray
import org.json.JSONObject

/** Small, reflection-free codecs for the few preference payloads shared by manager and hooks. */
object JsonCodec {
    fun encodeLocation(location: LastClickedLocation): String = JSONObject()
        .put("latitude", location.latitude)
        .put("longitude", location.longitude)
        .toString()

    fun decodeLocation(json: String): LastClickedLocation {
        val value = JSONObject(json)
        return LastClickedLocation(
            latitude = value.getDouble("latitude"),
            longitude = value.getDouble("longitude")
        )
    }

    fun encodeStrings(values: Collection<String>): String {
        val array = JSONArray()
        values.forEach(array::put)
        return array.toString()
    }

    fun decodeStringSet(json: String): Set<String> {
        val array = JSONArray(json)
        return buildSet(array.length()) {
            repeat(array.length()) { index ->
                array.optString(index).takeIf(String::isNotBlank)?.let(::add)
            }
        }
    }

    fun encodeStringMap(values: Map<String, String>): String {
        val value = JSONObject()
        values.toSortedMap().forEach(value::put)
        return value.toString()
    }

    fun decodeStringMapForEdit(json: String): Map<String, String> {
        val value = JSONObject(json)
        return buildMap {
            value.keys().forEach { key ->
                val item = value.get(key)
                require(key.isNotBlank() && item is String && item.isNotBlank())
                put(key, item)
            }
        }
    }

    fun decodeStringMap(json: String): Map<String, String> {
        val value = JSONObject(json)
        return buildMap {
            value.keys().forEach { key ->
                value.optString(key).takeIf(String::isNotBlank)?.let { put(key, it) }
            }
        }
    }

    fun encodeFavorites(values: List<FavoriteLocation>): String {
        val array = JSONArray()
        values.forEach { favorite ->
            array.put(
                JSONObject()
                    .put("name", favorite.name)
                    .put("address", favorite.address)
                    .put("latitude", favorite.latitude)
                    .put("longitude", favorite.longitude)
            )
        }
        return array.toString()
    }

    fun decodeFavorites(json: String): List<FavoriteLocation> {
        val array = JSONArray(json)
        return buildList(array.length()) {
            repeat(array.length()) { index ->
                val value = array.getJSONObject(index)
                val latitude = value.getDouble("latitude")
                val longitude = value.getDouble("longitude")
                require(latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0)
                add(
                    FavoriteLocation(
                        name = value.getString("name"),
                        address = value.optString("address", ""),
                        latitude = latitude,
                        longitude = longitude
                    )
                )
            }
        }
    }
}
