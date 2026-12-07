package org.example.project.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.InterpretationResult
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.repository.ApiKeyRepository
import kotlin.io.encoding.Base64

@Serializable
private data class EndpointTurnContextDto(
    val sourceLanguageName: String,
    val targetLanguageName: String,
    val detectedLanguage: String,
    val originalTranscription: String,
    val translatedText: String,
    val tone: String
)

@Serializable
private data class EndpointInterpretRequest(
    val audioBase64: String,
    val mimeType: String = "audio/wav",
    val sourceLanguageName: String,
    val sourceBcp47Tag: String,
    val targetLanguageName: String,
    val targetNativeName: String,
    val targetBcp47Tag: String,
    val autoDetectBilingual: Boolean = false,
    val recentTurns: List<EndpointTurnContextDto> = emptyList(),
    val localFallbackApiKey: String? = null
)

@Serializable
private data class EndpointErrorResponse(
    val error: String? = null
)

class BackendEndpointService(
    private val httpClient: HttpClient,
    private val json: Json,
    private val endpointUrlProvider: () -> String,
    private val appTokenProvider: () -> String
) : InterpretationRemoteDataSource {

    override suspend fun interpretAudio(
        apiKey: String,
        wavBytes: ByteArray,
        sourceLanguage: LanguageOption,
        targetLanguage: LanguageOption,
        recentTurns: List<ConversationTurn>,
        autoDetectBilingual: Boolean
    ): InterpretationResult {
        val rawBaseUrl = endpointUrlProvider().trim().trimEnd('/')
        if (rawBaseUrl.isEmpty()) {
            throw GeminiApiException("No hay Endpoint configurado.")
        }

        val isLocalServer = rawBaseUrl.contains("localhost") ||
            rawBaseUrl.contains("127.0.0.1") ||
            rawBaseUrl.contains("10.0.2.2")

        // Solo en un Emulador Android mapeamos 'localhost' -> '10.0.2.2'; en Desktop o teléfono físico con adb reverse usamos '127.0.0.1'
        val platform = org.example.project.getPlatform()
        val baseUrl = if (platform.isAndroid && platform.isAndroidEmulator) {
            rawBaseUrl.replace("://localhost", "://10.0.2.2")
        } else {
            rawBaseUrl.replace("://localhost", "://127.0.0.1")
        }
        val targetUrl = if (baseUrl.endsWith("/api/interpret")) {
            baseUrl
        } else {
            "$baseUrl/api/interpret"
        }
        val payload = EndpointInterpretRequest(
            audioBase64 = Base64.Default.encode(wavBytes),
            mimeType = "audio/wav",
            sourceLanguageName = sourceLanguage.displayName,
            sourceBcp47Tag = sourceLanguage.bcp47Tag,
            targetLanguageName = targetLanguage.displayName,
            targetNativeName = targetLanguage.nativeName,
            targetBcp47Tag = targetLanguage.bcp47Tag,
            autoDetectBilingual = autoDetectBilingual,
            recentTurns = recentTurns.map {
                EndpointTurnContextDto(
                    sourceLanguageName = it.sourceLanguage.displayName,
                    targetLanguageName = it.targetLanguage.displayName,
                    detectedLanguage = it.detectedLanguage,
                    originalTranscription = it.originalTranscription,
                    translatedText = it.translatedText,
                    tone = it.tone
                )
            },
            localFallbackApiKey = if (isLocalServer && apiKey.isNotBlank()) apiKey else null
        )

        println("[JTraductor Net] POST $targetUrl (${wavBytes.size} bytes WAV)")

        val requestJson = json.encodeToString(EndpointInterpretRequest.serializer(), payload)
        val token = appTokenProvider().trim()

        val response = try {
            httpClient.post(targetUrl) {
                if (token.isNotEmpty()) {
                    header(HttpHeaders.Authorization, "Bearer $token")
                }
                setBody(TextContent(requestJson, ContentType.Application.Json))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            throw GeminiApiException(
                "No se pudo conectar al Endpoint ($baseUrl). Verifica que el servidor esté activo (${e.message ?: "sin red"}).",
                e
            )
        }

        val bodyText = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val serverMsg = runCatching {
                json.decodeFromString(EndpointErrorResponse.serializer(), bodyText).error
            }.getOrNull()
            val friendly = when (response.status.value) {
                401, 403 -> "Token de acceso inválido o rechazado por el Endpoint (${response.status.value})."
                in 500..599 -> serverMsg ?: "El servidor Endpoint no pudo procesar el audio (${response.status.value})."
                else -> serverMsg ?: "Error HTTP ${response.status.value} desde Endpoint."
            }
            throw GeminiApiException(friendly)
        }

        return try {
            json.decodeFromString(InterpretationResult.serializer(), bodyText)
        } catch (e: Exception) {
            throw GeminiApiException("Respuesta JSON inesperada desde el Endpoint.", e)
        }
    }
}

/**
 * Delega automáticamente al Endpoint propio con Token cuando está configurado,
 * o a la API directa de Gemini cuando solo se configuró GEMINI_API_KEY.
 */
class HybridInterpretationDataSource(
    private val backendEndpointService: BackendEndpointService,
    private val geminiApiService: GeminiApiService,
    private val apiKeyRepository: ApiKeyRepository
) : InterpretationRemoteDataSource {

    @kotlin.concurrent.Volatile
    private var skipOfflineLocalEndpointReadsRemaining: Int = 0

    override suspend fun interpretAudio(
        apiKey: String,
        wavBytes: ByteArray,
        sourceLanguage: LanguageOption,
        targetLanguage: LanguageOption,
        recentTurns: List<ConversationTurn>,
        autoDetectBilingual: Boolean
    ): InterpretationResult {
        val endpointUrl = apiKeyRepository.effectiveEndpointUrl.value.trim()
        val isLocalEndpoint = endpointUrl.contains("localhost") ||
            endpointUrl.contains("127.0.0.1") ||
            endpointUrl.contains("10.0.2.2")
        val hasDirectGeminiKey = apiKey.trim().startsWith("AIza")

        if (endpointUrl.isNotBlank()) {
            if (isLocalEndpoint && hasDirectGeminiKey && skipOfflineLocalEndpointReadsRemaining > 0) {
                skipOfflineLocalEndpointReadsRemaining--
                return geminiApiService.interpretAudio(
                    apiKey = apiKey,
                    wavBytes = wavBytes,
                    sourceLanguage = sourceLanguage,
                    targetLanguage = targetLanguage,
                    recentTurns = recentTurns,
                    autoDetectBilingual = autoDetectBilingual
                )
            }

            return try {
                val res = backendEndpointService.interpretAudio(
                    apiKey = apiKey,
                    wavBytes = wavBytes,
                    sourceLanguage = sourceLanguage,
                    targetLanguage = targetLanguage,
                    recentTurns = recentTurns,
                    autoDetectBilingual = autoDetectBilingual
                )
                skipOfflineLocalEndpointReadsRemaining = 0
                res
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val isConnectionRefused = e.message?.contains("No se pudo conectar al Endpoint", ignoreCase = true) == true
                if (isLocalEndpoint && hasDirectGeminiKey && isConnectionRefused) {
                    // Si :server local está apagado pero hay API Key directa, traducir directo sin bloquear ni demorar los siguientes 12 turnos
                    skipOfflineLocalEndpointReadsRemaining = 12
                    geminiApiService.interpretAudio(
                        apiKey = apiKey,
                        wavBytes = wavBytes,
                        sourceLanguage = sourceLanguage,
                        targetLanguage = targetLanguage,
                        recentTurns = recentTurns,
                        autoDetectBilingual = autoDetectBilingual
                    )
                } else {
                    throw e
                }
            }
        }

        return geminiApiService.interpretAudio(
            apiKey = apiKey,
            wavBytes = wavBytes,
            sourceLanguage = sourceLanguage,
            targetLanguage = targetLanguage,
            recentTurns = recentTurns,
            autoDetectBilingual = autoDetectBilingual
        )
    }
}
