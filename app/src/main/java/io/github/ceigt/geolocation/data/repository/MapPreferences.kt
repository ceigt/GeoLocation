package io.github.ceigt.geolocation.data.repository

import io.github.ceigt.geolocation.data.*
import kotlinx.coroutines.flow.Flow

class AmapCredentials(val webKey: String = "", val securityCode: String = "")

/** Provider selection and decrypted keys are never shared with the hook process. */
internal class MapPreferences(private val local: LocalPreferences) {
    fun getBaiduMapAkFlow(): Flow<String> = local.observe(KEY_BAIDU_MAP_AK) {
        CredentialStore.read(it, KEY_BAIDU_MAP_AK, DEFAULT_BAIDU_MAP_AK)
    }

    suspend fun saveBaiduMapAk(ak: String) = local.commit(KEY_BAIDU_MAP_AK) {
        putString(KEY_BAIDU_MAP_AK, CredentialStore.encrypted(ak.trim()))
    }

    fun getMapProviderFlow(): Flow<MapProvider> = local.observe(KEY_MAP_PROVIDER) {
        MapProvider.fromStored(it.getString(KEY_MAP_PROVIDER, DEFAULT_MAP_PROVIDER))
    }

    suspend fun saveMapProvider(provider: MapProvider) =
        local.commit(KEY_MAP_PROVIDER) { putString(KEY_MAP_PROVIDER, provider.storedValue) }

    fun getAmapCredentialsFlow() = local.observe(KEY_AMAP_WEB_KEY, KEY_AMAP_SECURITY_CODE) { prefs ->
        val snapshot = prefs.all
        AmapCredentials(
            CredentialStore.readValue(snapshot[KEY_AMAP_WEB_KEY] as? String, KEY_AMAP_WEB_KEY),
            CredentialStore.readValue(snapshot[KEY_AMAP_SECURITY_CODE] as? String, KEY_AMAP_SECURITY_CODE)
        )
    }

    suspend fun saveAmapCredentials(key: String, code: String) =
        local.commit(setOf(KEY_AMAP_WEB_KEY, KEY_AMAP_SECURITY_CODE)) {
            putString(KEY_AMAP_WEB_KEY, CredentialStore.encrypted(key.trim()))
            putString(KEY_AMAP_SECURITY_CODE, CredentialStore.encrypted(code.trim()))
        }

    fun getGoogleMapsApiKeyFlow(): Flow<String> = local.observe(KEY_GOOGLE_MAPS_API_KEY) {
        CredentialStore.read(it, KEY_GOOGLE_MAPS_API_KEY, DEFAULT_GOOGLE_MAPS_API_KEY)
    }

    suspend fun saveGoogleMapsApiKey(key: String) =
        local.commit(KEY_GOOGLE_MAPS_API_KEY) {
            putString(KEY_GOOGLE_MAPS_API_KEY, CredentialStore.encrypted(key.trim()))
        }
}
