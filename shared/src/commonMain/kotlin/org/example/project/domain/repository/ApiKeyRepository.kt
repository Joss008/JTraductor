package org.example.project.domain.repository

import kotlinx.coroutines.flow.StateFlow

interface ApiKeyRepository {
    val effectiveApiKey: StateFlow<String>
    val effectiveEndpointUrl: StateFlow<String>
    val effectiveAppToken: StateFlow<String>
    val hasValidKey: StateFlow<Boolean>
    val isUsingCustomEndpoint: StateFlow<Boolean>

    fun getUserOverrideKey(): String
    fun getUserOverrideEndpointUrl(): String
    fun getUserOverrideAppToken(): String
    fun hasBuildConfigDefaultKey(): Boolean
    fun hasBuildConfigDefaultEndpoint(): Boolean

    fun saveUserApiKey(apiKey: String)
    fun saveEndpointConfig(endpointUrl: String, appToken: String)
    fun clearUserApiKey()
    fun clearEndpointConfig()
}
