package io.github.ceigt.geolocation.data.repository

import io.github.ceigt.geolocation.data.*
import kotlinx.coroutines.flow.Flow

class AmapCredentials(val webKey: String = "", val securityCode: String = "")

/** Provider selection and decrypted keys are never shared with the hook process. */
internal class MapPreferences(private val local: LocalPreferences) {
    fun settings(): Flow<MapSettings> = local.observe(
        KEY_MAP_PROVIDER, KEY_BAIDU_MAP_AK, KEY_AMAP_WEB_KEY, KEY_AMAP_SECURITY_CODE, KEY_GOOGLE_MAPS_API_KEY
    ) { prefs ->
        val snapshot = prefs.all
        val failures = mutableSetOf<MapProvider>()
        fun credential(provider: MapProvider, key: String, default: String = "") =
            CredentialStore.readValue(snapshot[key] as? String, default) { failures.add(provider) }
        MapSettings(
            MapProvider.fromStored(snapshot[KEY_MAP_PROVIDER] as? String ?: DEFAULT_MAP_PROVIDER),
            credential(MapProvider.BAIDU, KEY_BAIDU_MAP_AK, DEFAULT_BAIDU_MAP_AK),
            AmapCredentials(credential(MapProvider.AMAP, KEY_AMAP_WEB_KEY),
                credential(MapProvider.AMAP, KEY_AMAP_SECURITY_CODE)),
            credential(MapProvider.GOOGLE, KEY_GOOGLE_MAPS_API_KEY, DEFAULT_GOOGLE_MAPS_API_KEY),
            failures
        )
    }

    suspend fun saveBaiduMapAk(ak: String) = local.commit(KEY_BAIDU_MAP_AK) {
        putString(KEY_BAIDU_MAP_AK, CredentialStore.encrypted(ak.trim()))
    }

    suspend fun saveMapProvider(provider: MapProvider) =
        local.commit(KEY_MAP_PROVIDER) { putString(KEY_MAP_PROVIDER, provider.storedValue) }

    suspend fun saveAmapCredentials(key: String, code: String) =
        local.commit(setOf(KEY_AMAP_WEB_KEY, KEY_AMAP_SECURITY_CODE)) {
            putString(KEY_AMAP_WEB_KEY, CredentialStore.encrypted(key.trim()))
            putString(KEY_AMAP_SECURITY_CODE, CredentialStore.encrypted(code.trim()))
        }

    suspend fun saveGoogleMapsApiKey(key: String) =
        local.commit(KEY_GOOGLE_MAPS_API_KEY) {
            putString(KEY_GOOGLE_MAPS_API_KEY, CredentialStore.encrypted(key.trim()))
        }
}

internal class MapSettings(
    val provider: MapProvider,
    val baidu: String,
    val amap: AmapCredentials,
    val google: String,
    val unreadable: Set<MapProvider>
)
