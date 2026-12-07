package org.example.project.di

import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.example.project.data.remote.BackendEndpointService
import org.example.project.data.remote.GeminiApiService
import org.example.project.data.remote.HybridInterpretationDataSource
import org.example.project.data.remote.InterpretationRemoteDataSource
import org.example.project.data.repository.GeminiInterpreterRepository
import org.example.project.data.repository.SettingsApiKeyRepository
import org.example.project.domain.audio.AudioRecorder
import org.example.project.domain.audio.SpeechSynthesizer
import org.example.project.domain.repository.ApiKeyRepository
import org.example.project.domain.repository.InterpreterRepository
import org.example.project.presentation.InterpreterViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule: Module = module {
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
            explicitNulls = false
        }
    }

    single {
        val jsonInstance: Json = get()
        HttpClient {
            install(ContentNegotiation) {
                json(jsonInstance)
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 5_000
                requestTimeoutMillis = 25_000
                socketTimeoutMillis = 25_000
            }
        }
    }

    single { Settings() }

    single<ApiKeyRepository> { SettingsApiKeyRepository(settings = get()) }

    single { GeminiApiService(httpClient = get(), json = get()) }

    single {
        val repo: ApiKeyRepository = get()
        BackendEndpointService(
            httpClient = get(),
            json = get(),
            endpointUrlProvider = { repo.effectiveEndpointUrl.value },
            appTokenProvider = { repo.effectiveAppToken.value }
        )
    }

    single<InterpretationRemoteDataSource> {
        HybridInterpretationDataSource(
            backendEndpointService = get(),
            geminiApiService = get(),
            apiKeyRepository = get()
        )
    }

    single<InterpreterRepository> {
        GeminiInterpreterRepository(
            remoteDataSource = get(),
            apiKeyRepository = get()
        )
    }

    factory { AudioRecorder() }
    factory { SpeechSynthesizer() }

    viewModel {
        InterpreterViewModel(
            interpreterRepository = get(),
            apiKeyRepository = get(),
            audioRecorder = get(),
            speechSynthesizer = get()
        )
    }
}
