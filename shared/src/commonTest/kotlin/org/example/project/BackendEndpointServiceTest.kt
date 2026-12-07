package org.example.project

import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.example.project.data.remote.BackendEndpointService
import org.example.project.data.remote.GeminiApiService
import org.example.project.data.remote.HybridInterpretationDataSource
import org.example.project.data.repository.GeminiInterpreterRepository
import org.example.project.data.repository.SettingsApiKeyRepository
import org.example.project.domain.audio.WavEncoder
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.SpeakerSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackendEndpointServiceTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Test
    fun sendsBearerTokenToCustomEndpointAndSupportsBilingualDetection() = runTest {
        var capturedAuthHeader: String? = null
        var capturedUrl: String? = null

        val mockEngine = MockEngine { request ->
            capturedUrl = request.url.toString()
            capturedAuthHeader = request.headers[HttpHeaders.Authorization]
            respond(
                content = """
                    {
                      "detectedLanguage": "Inglés",
                      "originalTranscription": "Where is the nearest metro station?",
                      "translatedText": "¿Dónde está la estación de metro más cercana?",
                      "tone": "Pregunta"
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            )
        }

        val apiKeyRepo = SettingsApiKeyRepository(MapSettings()).apply {
            saveEndpointConfig("https://mi-backend.example.com", "secret-token-99")
        }
        val httpClient = HttpClient(mockEngine)
        val endpointService = BackendEndpointService(
            httpClient = httpClient,
            json = json,
            endpointUrlProvider = { apiKeyRepo.effectiveEndpointUrl.value },
            appTokenProvider = { apiKeyRepo.effectiveAppToken.value }
        )
        val hybrid = HybridInterpretationDataSource(
            backendEndpointService = endpointService,
            geminiApiService = GeminiApiService(httpClient, json),
            apiKeyRepository = apiKeyRepo
        )
        val repo = GeminiInterpreterRepository(hybrid, apiKeyRepo)

        val wav = WavEncoder.encodePcm16Mono16kHz(ByteArray(16_000))
        val res = repo.interpretAudio(
            wavBytes = wav,
            speaker = SpeakerSide.SPEAKER_A,
            sourceLanguage = LanguageOption.SPANISH,
            targetLanguage = LanguageOption.ENGLISH,
            autoDetectBilingual = true
        )

        assertTrue(res.isSuccess)
        assertEquals("https://mi-backend.example.com/api/interpret", capturedUrl)
        assertEquals("Bearer secret-token-99", capturedAuthHeader)

        val turn = res.getOrThrow()
        // Al detectar Inglés cuando source=Español/target=Inglés, autoDetectBilingual invierte origen/destino
        assertEquals(LanguageOption.ENGLISH.code, turn.sourceLanguage.code)
        assertEquals(LanguageOption.SPANISH.code, turn.targetLanguage.code)
        assertEquals(SpeakerSide.SPEAKER_B, turn.speaker)
    }
}
