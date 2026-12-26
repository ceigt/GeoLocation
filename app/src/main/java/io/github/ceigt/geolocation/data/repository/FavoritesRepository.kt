package io.github.ceigt.geolocation.data.repository

import android.util.Log
import io.github.ceigt.geolocation.data.*
import io.github.ceigt.geolocation.data.model.FavoriteLocation
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow

internal class FavoritesRepository(private val local: LocalPreferences) {
    private companion object {
        val favoritesMutex = Mutex()
    }

    fun getFavoritesFlow(): Flow<List<FavoriteLocation>> =
        local.observe(KEY_FAVORITES) { parseFavorites(it.getString(KEY_FAVORITES, null)) }

    suspend fun addFavorite(favorite: FavoriteLocation) {
        favoritesMutex.withLock {
            val updated = favoritesForEdit().toMutableList().apply { add(favorite) }
            saveFavorites(updated)
        }
    }

    suspend fun removeFavorite(favorite: FavoriteLocation) {
        favoritesMutex.withLock {
            val updated = favoritesForEdit().toMutableList().apply { remove(favorite) }
            saveFavorites(updated)
        }
    }

    fun getFavorites(): List<FavoriteLocation> = parseFavorites(local.prefs.getString(KEY_FAVORITES, null))

    private fun favoritesForEdit(): List<FavoriteLocation> {
        val json = local.prefs.getString(KEY_FAVORITES, null)
        return if (json.isNullOrBlank()) emptyList() else JsonCodec.decodeFavorites(json)
    }

    private suspend fun saveFavorites(favorites: List<FavoriteLocation>) {
        val json = JsonCodec.encodeFavorites(favorites)
        local.commit(KEY_FAVORITES) { putString(KEY_FAVORITES, json) }
    }

    private fun parseFavorites(json: String?): List<FavoriteLocation> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            JsonCodec.decodeFavorites(json)
        } catch (e: Exception) {
            Log.e("FavoritesRepository", "Cannot decode favorites: ${e.javaClass.simpleName}")
            emptyList()
        }
    }
}
