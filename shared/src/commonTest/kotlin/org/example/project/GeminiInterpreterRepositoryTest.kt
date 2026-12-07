package org.example.project

import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.example.project.data.remote.GeminiApiService
import org.example.project.data.remote.GeminiGenerateContentRequest
import org.example.project.data.repository.GeminiInterpreterRepository
import org.example.project.data.repository.SettingsApiKeyRepository
import org.example.project.domain.audio.WavEncoder
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.SpeakerSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GeminiInterpreterRepositoryTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Test
    fun rejectsShortRecordingsUnder280ms() = runTest {
        val settings = MapSettings()
        val apiKeyRepo = SettingsApiKeyRepository(settings).apply { saveUserApiKey("test-key") }
        val mockEngine = MockEngine { error("No debe llamar a red si la grabación es muy corta") }
        val repo = GeminiInterpreterRepository(GeminiApiService(HttpClient(mockEngine), json), apiKeyRepo)

        // 100ms de audio (3200 bytes PCM)
        val shortWav = WavEncoder.encodePcm16Mono16kHz(ByteArray(3200))
        val result = repo.interpretAudio(
            wavBytes = shortWav,
            speaker = SpeakerSide.SPEAKER_A,
            sourceLanguage = LanguageOption.SPANISH,
            targetLanguage = LanguageOption.ENGLISH
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("corta") == true)
    }

    @Test
    fun enforcesMax6TurnContextWindowAndClearsSessionCleanly() = runTest {
        val capturedRequests = mutableListOf<GeminiGenerateContentRequest>()
        var turnNumber = 0

        val mockEngine = MockEngine { request: HttpRequestData ->
            val url = request.url.toString()
            if (url.endsWith("/models")) {
                respond(
                    content = """{"models":[{"name":"models/gemini-flash-latest","supportedGenerationMethods":["generateContent"]}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            } else {
                val bodyText = (request.body as TextContent).text
                val parsedReq = json.decodeFromString(GeminiGenerateContentRequest.serializer(), bodyText)
                capturedRequests.add(parsedReq)

                turnNumber++
                respond(
                    content = """
                        {
                          "candidates": [
                            {
                              "content": {
                                "role": "model",
                                "parts": [
                                  {
                                    "text": "{\"detectedLanguage\":\"Español\",\"originalTranscription\":\"Frase $turnNumber\",\"translatedText\":\"Phrase $turnNumber\",\"tone\":\"Casual\"}"
                                  }
                                ]
                              }
                            }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        }

        val apiKeyRepo = SettingsApiKeyRepository(MapSettings()).apply { saveUserApiKey("test-key") }
        val repo = GeminiInterpreterRepository(GeminiApiService(HttpClient(mockEngine), json), apiKeyRepo)
        val validWav = WavEncoder.encodePcm16Mono16kHz(ByteArray(16_000))

        // Ejecutamos 8 turnos consecutivos
        repeat(8) { idx ->
            val res = repo.interpretAudio(
                wavBytes = validWav,
                speaker = if (idx % 2 == 0) SpeakerSide.SPEAKER_A else SpeakerSide.SPEAKER_B,
                sourceLanguage = LanguageOption.SPANISH,
                targetLanguage = LanguageOption.ENGLISH
            )
            assertTrue(res.isSuccess)
        }

        assertEquals(8, repo.conversationHistory.value.size)
        assertEquals(8, repo.conversationHistory.value.last().sequenceNumber)

        // En el 8vo turno, contents debe contener máximo 6 turnos previos (6*2 = 12 mensajes) + 1 mensaje actual = 13
        val eighthRequest = capturedRequests.last()
        assertEquals(13, eighthRequest.contents.size)
        assertTrue(eighthRequest.contents.first().parts.first().text?.contains("Frase 2") == true)

        // Modo Reunión con maxContextTurns = 2 debe enviar solo 2 turnos previos (2*2 = 4 mensajes) + 1 actual = 5
        val meetingRes = repo.interpretAudio(
            wavBytes = validWav,
            speaker = SpeakerSide.SPEAKER_B,
            sourceLanguage = LanguageOption.ENGLISH,
            targetLanguage = LanguageOption.SPANISH,
            maxContextTurns = 2
        )
        assertTrue(meetingRes.isSuccess)
        val meetingRequest = capturedRequests.last()
        assertEquals(5, meetingRequest.contents.size)

        // Limpiar sesión debe reiniciar historial y contador
        repo.clearSession()
        assertEquals(0, repo.conversationHistory.value.size)
    }
}
