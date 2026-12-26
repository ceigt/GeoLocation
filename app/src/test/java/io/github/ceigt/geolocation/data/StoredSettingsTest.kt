package io.github.ceigt.geolocation.data

import io.github.ceigt.geolocation.data.repository.CredentialStore
import org.junit.Assert.*
import org.junit.Test

class StoredSettingsTest {
    @Test fun invalidMapEntriesCannotBeSilentlyRewritten() {
        for (raw in listOf("{", """{"pkg":null}""", """{"pkg":7}""", """{"pkg":""}""")) {
            assertTrue(runCatching { JsonCodec.decodeStringMapForEdit(raw) }.isFailure)
        }
        val value = JsonCodec.decodeStringMapForEdit("""{"other":"future","pkg":"GCJ02"}""")
        assertEquals("future", value["other"])
    }

    @Test fun absentAndUnreadableCredentialsAreDifferent() {
        var errors = 0
        assertEquals("", CredentialStore.readValue(null) { errors++ })
        assertEquals(0, errors)
        assertEquals("", CredentialStore.readValue("enc:v1:AA==") { errors++ })
        assertEquals(1, errors)
    }
}
