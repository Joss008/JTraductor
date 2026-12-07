package org.example.project.data.repository

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.example.project.config.AppBuildConfig
import org.example.project.domain.repository.ApiKeyRepository
import org.example.project.getPlatform

class SettingsApiKeyRepository(
    private val settings: Settings
) : ApiKeyRepository {

    companion object {
        private const val KEY_GEMINI_API_OVERRIDE = "gemini_api_key_override"
        private const val KEY_ENDPOINT_URL_OVERRIDE = "jtraductor_endpoint_url_override"
        private const val KEY_APP_TOKEN_OVERRIDE = "jtraductor_app_token_override"
        private const val KEY_CONNECTION_MODE = "jtraductor_connection_mode"
        private const val MODE_API_KEY = "api_key"
        private const val MODE_ENDPOINT = "endpoint"
    }

    private val _effectiveApiKey = MutableStateFlow(resolveEffectiveKey())
    override val effectiveApiKey: StateFlow<String> = _effectiveApiKey.asStateFlow()

    private val _effectiveEndpointUrl = MutableStateFlow(resolveEffectiveEndpointUrl())
    override val effectiveEndpointUrl: StateFlow<String> = _effectiveEndpointUrl.asStateFlow()

    private val _effectiveAppToken = MutableStateFlow(resolveEffectiveAppToken())
    override val effectiveAppToken: StateFlow<String> = _effectiveAppToken.asStateFlow()

    private val _isUsingCustomEndpoint = MutableStateFlow(_effectiveEndpointUrl.value.isNotBlank())
    override val isUsingCustomEndpoint: StateFlow<Boolean> = _isUsingCustomEndpoint.asStateFlow()

    private val _hasValidKey = MutableStateFlow(computeHasValidConfig())
    override val hasValidKey: StateFlow<Boolean> = _hasValidKey.asStateFlow()

    override fun getUserOverrideKey(): String =
        settings.getString(KEY_GEMINI_API_OVERRIDE, "").trim()

    override fun getUserOverrideEndpointUrl(): String =
        settings.getString(KEY_ENDPOINT_URL_OVERRIDE, "").trim()

    override fun getUserOverrideAppToken(): String =
        settings.getString(KEY_APP_TOKEN_OVERRIDE, "").trim()

    override fun hasBuildConfigDefaultKey(): Boolean =
        AppBuildConfig.DEFAULT_GEMINI_API_KEY.isNotBlank()

    override fun hasBuildConfigDefaultEndpoint(): Boolean =
        usableBuildConfigDefaultEndpoint().isNotBlank()

    override fun saveUserApiKey(apiKey: String) {
        val sanitized = apiKey.trim()
        if (sanitized.isEmpty()) {
            settings.remove(KEY_GEMINI_API_OVERRIDE)
            if (settings.getString(KEY_CONNECTION_MODE, "") == MODE_API_KEY) {
                settings.remove(KEY_CONNECTION_MODE)
            }
        } else {
            settings.putString(KEY_GEMINI_API_OVERRIDE, sanitized)
            // Si el usuario guarda explícitamente una API Key directa y no puso un Endpoint manual, usar modo directo sin pasar por localhost
            if (getUserOverrideEndpointUrl().isEmpty()) {
                settings.putString(KEY_CONNECTION_MODE, MODE_API_KEY)
            }
        }
        refreshState()
    }

    override fun saveEndpointConfig(endpointUrl: String, appToken: String) {
        val cleanUrl = endpointUrl.trim().trimEnd('/')
        val cleanToken = appToken.trim()
        if (cleanUrl.isEmpty()) {
            settings.remove(KEY_ENDPOINT_URL_OVERRIDE)
            if (settings.getString(KEY_CONNECTION_MODE, "") == MODE_ENDPOINT) {
                settings.remove(KEY_CONNECTION_MODE)
            }
        } else {
            settings.putString(KEY_ENDPOINT_URL_OVERRIDE, cleanUrl)
            settings.putString(KEY_CONNECTION_MODE, MODE_ENDPOINT)
        }
        if (cleanToken.isEmpty()) {
            settings.remove(KEY_APP_TOKEN_OVERRIDE)
        } else {
            settings.putString(KEY_APP_TOKEN_OVERRIDE, cleanToken)
        }
        refreshState()
    }

    override fun clearUserApiKey() {
        settings.remove(KEY_GEMINI_API_OVERRIDE)
        if (settings.getString(KEY_CONNECTION_MODE, "") == MODE_API_KEY) {
            settings.remove(KEY_CONNECTION_MODE)
        }
        refreshState()
    }

    override fun clearEndpointConfig() {
        settings.remove(KEY_ENDPOINT_URL_OVERRIDE)
        settings.remove(KEY_APP_TOKEN_OVERRIDE)
        if (settings.getString(KEY_CONNECTION_MODE, "") == MODE_ENDPOINT) {
            settings.remove(KEY_CONNECTION_MODE)
        }
        refreshState()
    }

    private fun refreshState() {
        _effectiveApiKey.value = resolveEffectiveKey()
        _effectiveEndpointUrl.value = resolveEffectiveEndpointUrl()
        _effectiveAppToken.value = resolveEffectiveAppToken()
        _isUsingCustomEndpoint.value = _effectiveEndpointUrl.value.isNotBlank()
        _hasValidKey.value = computeHasValidConfig()
    }

    private fun computeHasValidConfig(): Boolean =
        _effectiveEndpointUrl.value.isNotBlank() || _effectiveApiKey.value.isNotBlank()

    private fun resolveEffectiveKey(): String {
        val overrideKey = getUserOverrideKey()
        return overrideKey.ifEmpty { AppBuildConfig.DEFAULT_GEMINI_API_KEY.trim() }
    }

    private fun usableBuildConfigDefaultEndpoint(): String {
        val defaultUrl = AppBuildConfig.DEFAULT_ENDPOINT_URL.trim().trimEnd('/')
        if (defaultUrl.isEmpty()) return ""
        val platform = getPlatform()
        val isLocalhostUrl = defaultUrl.contains("localhost") || defaultUrl.contains("127.0.0.1")
        // En un teléfono Android físico real, el 'localhost:8080' de la PC donde se compiló nunca aplica por defecto
        if (platform.isAndroid && !platform.isAndroidEmulator && isLocalhostUrl) {
            return ""
        }
        return defaultUrl
    }

    private fun resolveEffectiveEndpointUrl(): String {
        val overrideUrl = getUserOverrideEndpointUrl()
        if (overrideUrl.isNotEmpty()) return overrideUrl

        // Si el usuario eligió explícitamente usar su Gemini API Key directa en Ajustes, no forzar el localhost de compilación
        val mode = settings.getString(KEY_CONNECTION_MODE, "")
        if (mode == MODE_API_KEY && getUserOverrideKey().isNotEmpty()) {
            return ""
        }
        return usableBuildConfigDefaultEndpoint()
    }

    private fun resolveEffectiveAppToken(): String {
        val overrideToken = getUserOverrideAppToken()
        return overrideToken.ifEmpty { AppBuildConfig.DEFAULT_APP_TOKEN.trim() }
    }
}
