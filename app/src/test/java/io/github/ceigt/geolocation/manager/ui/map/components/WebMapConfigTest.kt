package io.github.ceigt.geolocation.manager.ui.map.components

import io.github.ceigt.geolocation.data.MapProvider
import io.github.ceigt.geolocation.data.geo.GeoPoint
import org.junit.Assert.*
import org.junit.Test

class WebMapConfigTest {
    private val config = WebMapConfig(MapProvider.AMAP, " b ", " a ", " secret ", " g ")

    @Test fun inactiveCredentialChangesDoNotRecreateTheMap() {
        val selected = config.normalized()
        assertEquals(WebMapConfig(MapProvider.AMAP, "", "a", "secret", ""), selected)
        assertEquals(selected, config.copy(googleMapsApiKey = "new", baiduMapAk = "other").normalized())
        assertNotEquals(selected, config.copy(amapSecurityCode = "new").normalized())
    }

    @Test fun providersOnlyReceiveTheirOwnKeys() {
        assertEquals(WebMapConfig(MapProvider.GOOGLE, "", "", "", "g"),
            config.copy(provider = MapProvider.GOOGLE).normalized())
        assertEquals(WebMapConfig(MapProvider.BAIDU, "b", "", "", ""),
            config.copy(provider = MapProvider.BAIDU).normalized())
    }

    @Test fun diagnosticTextOmitsKeys() {
        assertEquals("WebMapConfig(provider=AMAP)", config.toString())
    }

    @Test fun rejectInvalidSearchCoordinates() {
        assertFalse(GeoPoint(Double.NaN, 0.0).inBounds())
        assertFalse(GeoPoint(91.0, 0.0).inBounds())
        assertFalse(GeoPoint(0.0, -180.01).inBounds())
        assertTrue(GeoPoint(-90.0, 180.0).inBounds())
    }
}
