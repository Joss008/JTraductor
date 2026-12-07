package org.example.project

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.example.project.data.remote.GeminiApiException
import org.example.project.data.remote.GeminiApiService
import org.example.project.domain.audio.WavEncoder
import org.example.project.domain.model.LanguageOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GeminiApiServiceTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    private fun sampleWav(): ByteArray = WavEncoder.encodePcm16Mono16kHz(ByteArray(16_000))

    @Test
    fun rotatesOn404And503AndCachesWorkingFlashLiteModel() = runTest {
        val requestedUrls = mutableListOf<String>()

        val mockEngine = MockEngine { request ->
            val url = request.url.toString()
            requestedUrls.add(url)

            when {
                url.endsWith("/models") -> respond(
                    content = """
                        {
                          "models": [
                            { "name": "models/gemini-3.5-flash-lite", "supportedGenerationMethods": ["generateContent"] },
                            { "name": "models/gemini-flash-latest", "supportedGenerationMethods": ["generateContent"] },
                            { "name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"] }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
                url.contains("gemini-3.5-flash-lite:generateContent") -> respond(
                    content = """{"error":{"code":503,"message":"Model overloaded"}}""",
                    status = HttpStatusCode.ServiceUnavailable,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
                url.contains("gemini-flash-latest:generateContent") -> respond(
                    content = """
                        {
                          "candidates": [
                            {
                              "content": {
                                "role": "model",
                                "parts": [
                                  { "thought": true, "text": "thinking..." },
                                  { "text": "{\"detectedLanguage\":\"Español\",\"originalTranscription\":\"Hola mundo\",\"translatedText\":\"Hello world\",\"tone\":\"Amigable\"}" }
                                ]
                              }
                            }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
                else -> respond(
                    content = """{"error":{"code":404,"message":"Not found"}}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        }

        val service = GeminiApiService(HttpClient(mockEngine), json)

        // Primera llamada: descubre modelos, salta 503 en flash-lite y acierta en gemini-flash-latest
        val firstResult = service.interpretAudio(
            apiKey = "test-api-key",
            wavBytes = sampleWav(),
            sourceLanguage = LanguageOption.SPANISH,
            targetLanguage = LanguageOption.ENGLISH,
            recentTurns = emptyList()
        )

        assertEquals("Hola mundo", firstResult.originalTranscription)
        assertEquals("Hello world", firstResult.translatedText)
        assertEquals("Amigable", firstResult.tone)

        // Segunda llamada: debe usar directamente el modelo en caché (gemini-flash-latest)
        requestedUrls.clear()
        val secondResult = service.interpretAudio(
            apiKey = "test-api-key",
            wavBytes = sampleWav(),
            sourceLanguage = LanguageOption.SPANISH,
            targetLanguage = LanguageOption.ENGLISH,
            recentTurns = emptyList()
        )

        assertEquals("Hello world", secondResult.translatedText)
        assertTrue(
            requestedUrls.first().contains("gemini-flash-latest:generateContent"),
            "La segunda llamada debe ir directo al modelo cacheado"
        )
    }

    @Test
    fun failsFastOnInvalidApiKey403WithoutRetryingAllModels() = runTest {
        var generateCalls = 0
        val mockEngine = MockEngine { request ->
            val url = request.url.toString()
            if (url.endsWith("/models")) {
                respond(
                    content = """{"models":[{"name":"models/gemini-flash-latest","supportedGenerationMethods":["generateContent"]}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            } else {
                generateCalls++
                respond(
                    content = """{"error":{"code":403,"message":"API key not valid"}}""",
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        }

        val service = GeminiApiService(HttpClient(mockEngine), json)
        assertFailsWith<GeminiApiException> {
            service.interpretAudio(
                apiKey = "bad-key",
                wavBytes = sampleWav(),
                sourceLanguage = LanguageOption.SPANISH,
                targetLanguage = LanguageOption.ENGLISH,
                recentTurns = emptyList()
            )
        }
        assertEquals(1, generateCalls)
    }
}
