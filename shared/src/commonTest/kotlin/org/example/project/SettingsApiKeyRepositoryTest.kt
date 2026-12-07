package org.example.project

import com.russhwolf.settings.MapSettings
import org.example.project.data.repository.SettingsApiKeyRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsApiKeyRepositoryTest {
    @Test
    fun savesAndClearsUserOverrideApiKey() {
        val settings = MapSettings()
        val repo = SettingsApiKeyRepository(settings)

        assertEquals("", repo.getUserOverrideKey())

        repo.saveUserApiKey("  AIzaTestKey12345  ")
        assertEquals("AIzaTestKey12345", repo.getUserOverrideKey())
        assertEquals("AIzaTestKey12345", repo.effectiveApiKey.value)
        assertEquals("", repo.effectiveEndpointUrl.value)
        assertFalse(repo.isUsingCustomEndpoint.value)
        assertTrue(repo.hasValidKey.value)

        repo.saveEndpointConfig("https://api.midominio.com/", "token-123")
        assertEquals("https://api.midominio.com", repo.effectiveEndpointUrl.value)
        assertEquals("token-123", repo.effectiveAppToken.value)
        assertTrue(repo.isUsingCustomEndpoint.value)

        repo.clearEndpointConfig()
        repo.clearUserApiKey()
        assertEquals("", repo.getUserOverrideKey())
        if (!repo.hasBuildConfigDefaultKey() && !repo.hasBuildConfigDefaultEndpoint()) {
            assertFalse(repo.hasValidKey.value)
        }
    }
}
