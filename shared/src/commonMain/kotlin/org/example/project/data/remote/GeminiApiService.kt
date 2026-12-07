package org.example.project.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.InterpretationResult
import org.example.project.domain.model.LanguageOption
import kotlin.concurrent.Volatile
import kotlin.io.encoding.Base64
import kotlin.random.Random

class GeminiApiException(message: String, cause: Throwable? = null) : Exception(message, cause)

class GeminiApiService(
    private val httpClient: HttpClient,
    private val json: Json
) : InterpretationRemoteDataSource {
    companion object {
        private const val BASE_V1BETA_URL = "https://generativelanguage.googleapis.com/v1beta"
        private const val AUDIO_WAV_MIME_TYPE = "audio/wav"

        /**
         * Cadena priorizada de modelos multimodales rápidos (Flash-Lite y Flash).
         * En el nivel gratuito de Google AI Studio, los pools de Flash-Lite tienen
         * mucha menor congestión (casi cero errores 503) y menor latencia para voz en tiempo real.
         */
        private val STATIC_FALLBACK_MODELS = listOf(
            "gemini-2.5-flash-lite",
            "gemini-flash-lite-latest",
            "gemini-2.0-flash-lite",
            "gemini-3.5-flash-lite",
            "gemini-flash-latest",
            "gemini-2.5-flash",
            "gemini-2.0-flash"
        )

        private val TRANSIENT_CAPACITY_CODES = setOf(429, 500, 502, 503, 504)
    }

    @Volatile
    private var cachedWorkingModelId: String? = null

    @Volatile
    private var cachedForKeyHash: Int = 0

    private val unavailable404Models = mutableSetOf<String>()
    private val modelsRejectingThinkingConfig = mutableSetOf<String>()
    private var discoveredAccountModels: List<String>? = null

    override suspend fun interpretAudio(
        apiKey: String,
        wavBytes: ByteArray,
        sourceLanguage: LanguageOption,
        targetLanguage: LanguageOption,
        recentTurns: List<ConversationTurn>,
        autoDetectBilingual: Boolean
    ): InterpretationResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw GeminiApiException(
                "No se ha configurado GEMINI_API_KEY. Ábrelo en Ajustes (icono de llave) o defínelo en local.properties."
            )
        }

        val keyHash = cleanKey.hashCode()
        if (cachedForKeyHash != keyHash) {
            cachedWorkingModelId = null
            unavailable404Models.clear()
            modelsRejectingThinkingConfig.clear()
            discoveredAccountModels = null
            cachedForKeyHash = keyHash
        }

        val base64Audio = Base64.Default.encode(wavBytes)
        val fastRequestPayload = buildRequestPayload(
            base64Audio = base64Audio,
            sourceLanguage = sourceLanguage,
            targetLanguage = targetLanguage,
            recentTurns = recentTurns,
            autoDetectBilingual = autoDetectBilingual,
            disableThinking = true
        )
        val plainRequestPayload = fastRequestPayload.copy(
            generationConfig = fastRequestPayload.generationConfig.copy(thinkingConfig = null)
        )
        val fastRequestJson = json.encodeToString(
            GeminiGenerateContentRequest.serializer(),
            fastRequestPayload
        )
        val plainRequestJson = json.encodeToString(
            GeminiGenerateContentRequest.serializer(),
            plainRequestPayload
        )

        var lastTransientStatus: Int? = null
        var lastErrorMessage: String? = null

        // Hasta 2 rondas completas (con backoff exponencial entre rondas si hay pico global 503/429)
        for (round in 0..1) {
            if (round > 0) {
                delay(1_100L + Random.nextLong(250L, 750L))
            }

            val candidates = buildCandidateModelChain(cleanKey, forceDiscovery = round > 0)
            var triedAnyInRound = false

            for (modelId in candidates) {
                if (modelId in unavailable404Models) continue
                triedAnyInRound = true

                val initialJson = if (modelId in modelsRejectingThinkingConfig) plainRequestJson else fastRequestJson
                var response = executeGenerateContent(cleanKey, modelId, initialJson)
                var statusCode = response.status.value

                // Si un modelo puntual rechaza thinkingConfig (ej. "Request contains an invalid argument" o "thinking"),
                // reintentar de inmediato sin thinkingConfig siempre que no sea un error de API key inválida
                if (statusCode == 400 && modelId !in modelsRejectingThinkingConfig) {
                    val bodyText400 = response.bodyAsText()
                    val apiErrorMessage = extractApiErrorMessage(bodyText400)
                    if (apiErrorMessage?.contains("API key", ignoreCase = true) == true) {
                        throw GeminiApiException(
                            "La clave GEMINI_API_KEY no es válida. Revísala en el diálogo de Ajustes."
                        )
                    }
                    modelsRejectingThinkingConfig.add(modelId)
                    response = executeGenerateContent(cleanKey, modelId, plainRequestJson)
                    statusCode = response.status.value
                }

                // Si ese modelo sigue devolviendo 400 tras quitar thinkingConfig (y no es error de API key), probar el siguiente modelo
                if (statusCode == 400) {
                    val bodyText400 = response.bodyAsText()
                    val apiErrorMessage = extractApiErrorMessage(bodyText400)
                    if (apiErrorMessage?.contains("API key", ignoreCase = true) == true) {
                        throw GeminiApiException(
                            "La clave GEMINI_API_KEY no es válida. Revísala en el diálogo de Ajustes."
                        )
                    }
                    lastErrorMessage = apiErrorMessage ?: "Solicitud inválida (400) en $modelId"
                    if (cachedWorkingModelId == modelId) {
                        cachedWorkingModelId = null
                    }
                    continue
                }

                // Si el modelo no existe para esta cuenta (404), descartarlo y probar el siguiente
                if (statusCode == 404) {
                    unavailable404Models.add(modelId)
                    if (cachedWorkingModelId == modelId) {
                        cachedWorkingModelId = null
                    }
                    lastErrorMessage = extractApiErrorMessage(response.bodyAsText())
                    continue
                }

                // Si ese modelo puntual está saturado (503) o con rate-limit por modelo (429/5xx),
                // rotar inmediatamente al siguiente modelo disponible (ej. Flash-Lite)
                if (statusCode in TRANSIENT_CAPACITY_CODES) {
                    val bodyText = response.bodyAsText()
                    lastTransientStatus = statusCode
                    lastErrorMessage = extractApiErrorMessage(bodyText)
                    if (cachedWorkingModelId == modelId) {
                        cachedWorkingModelId = null
                    }
                    // Pequeña pausa corta antes de saltar al pool del siguiente modelo
                    delay(180L)
                    continue
                }

                // Cualquier otro estado (200 OK o error de autenticación/esquema 400/401/403) se procesa directo
                val result = parseGenerateContentResponse(response)
                cachedWorkingModelId = modelId
                return result
            }

            // Si en la primera ronda todos dieron 404 y aún no habíamos consultado /v1beta/models, forzar descubrimiento
            if (!triedAnyInRound || lastTransientStatus == null) {
                val discovered = ensureDiscoveredModels(cleanKey)
                val remaining = discovered.filter { it !in unavailable404Models }
                if (remaining.isEmpty() && lastTransientStatus == null) {
                    break
                }
            }
        }

        if (lastTransientStatus != null) {
            val detail = lastErrorMessage?.let { " ($it)" }.orEmpty()
            throw GeminiApiException(
                "Todos los modelos Gemini Flash están con alta demanda temporal (HTTP $lastTransientStatus)$detail. Espera unos segundos y vuelve a intentarlo."
            )
        }

        throw GeminiApiException(
            "No se encontró un modelo Gemini multimodal activo para esta API Key (${lastErrorMessage ?: "404"})."
        )
    }

    private suspend fun buildCandidateModelChain(
        apiKey: String,
        forceDiscovery: Boolean
    ): List<String> {
        if (forceDiscovery) {
            ensureDiscoveredModels(apiKey)
        }

        val discovered = discoveredAccountModels.orEmpty()

        return buildList {
            cachedWorkingModelId?.let { if (it !in unavailable404Models) add(it) }

            // Si pudimos listar los modelos reales de la cuenta, priorizar los que sí existen en esa lista
            if (discovered.isNotEmpty()) {
                val discoveredSet = discovered.toSet()
                STATIC_FALLBACK_MODELS.forEach { preferred ->
                    if (preferred in discoveredSet && preferred !in this && preferred !in unavailable404Models) {
                        add(preferred)
                    }
                }
                discovered.forEach { liveModel ->
                    if (liveModel !in this && liveModel !in unavailable404Models) {
                        add(liveModel)
                    }
                }
            } else {
                STATIC_FALLBACK_MODELS.forEach { fallback ->
                    if (fallback !in this && fallback !in unavailable404Models) {
                        add(fallback)
                    }
                }
            }
        }
    }

    private suspend fun ensureDiscoveredModels(apiKey: String): List<String> {
        discoveredAccountModels?.let { return it }

        val fetched = try {
            val response = httpClient.get("$BASE_V1BETA_URL/models") {
                header("x-goog-api-key", apiKey)
            }
            if (!response.status.isSuccess()) {
                emptyList()
            } else {
                val raw = response.bodyAsText()
                val listResponse = json.decodeFromString(GeminiModelsListResponse.serializer(), raw)

                val eligible = listResponse.models
                    .filter { "generateContent" in it.supportedGenerationMethods }
                    .map { it.name.removePrefix("models/") }
                    .filter { id ->
                        val lower = id.lowercase()
                        lower.startsWith("gemini") &&
                            !lower.contains("tts") &&
                            !lower.contains("image") &&
                            !lower.contains("embedding") &&
                            !lower.contains("aqa") &&
                            !lower.contains("veo") &&
                            !lower.contains("imagen") &&
                            !lower.contains("robotics") &&
                            !lower.contains("computer-use")
                    }

                // Ordenar priorizando flash-lite -> flash -> resto, para mínima latencia y máxima disponibilidad
                val flashLite = eligible.filter {
                    it.contains("flash-lite", ignoreCase = true)
                }
                val flashStandard = eligible.filter {
                    it.contains("flash", ignoreCase = true) && !it.contains("flash-lite", ignoreCase = true)
                }
                val others = eligible.filter {
                    !it.contains("flash", ignoreCase = true)
                }
                flashLite + flashStandard + others
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            emptyList()
        }

        if (fetched.isNotEmpty()) {
            discoveredAccountModels = fetched
        }
        return fetched
    }

    private suspend fun executeGenerateContent(
        apiKey: String,
        modelId: String,
        requestJson: String
    ): HttpResponse {
        val cleanModelId = modelId.removePrefix("models/")
        val url = "$BASE_V1BETA_URL/models/$cleanModelId:generateContent"
        return try {
            httpClient.post(url) {
                header("x-goog-api-key", apiKey)
                setBody(TextContent(requestJson, ContentType.Application.Json))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            throw GeminiApiException(
                "Error de conexión con la API de Gemini. Verifica tu conexión a internet (${e.message ?: "sin red"}).",
                e
            )
        }
    }

    private suspend fun parseGenerateContentResponse(response: HttpResponse): InterpretationResult {
        val rawBody = response.bodyAsText()

        if (!response.status.isSuccess()) {
            val apiErrorMessage = extractApiErrorMessage(rawBody)
            val friendlyError = when (response.status.value) {
                400 -> if (apiErrorMessage?.contains("API key", ignoreCase = true) == true) {
                    "La clave GEMINI_API_KEY no es válida. Revísala en el diálogo de Ajustes."
                } else {
                    "Solicitud inválida a Gemini (400): ${apiErrorMessage ?: "revisa el formato de audio o la API Key"}."
                }
                401, 403 -> "Acceso denegado (${response.status.value}): verifica que tu GEMINI_API_KEY sea correcta y tenga permisos."
                429 -> "Límite de cuota alcanzado en Gemini API (429). Espera unos segundos e inténtalo de nuevo."
                in 500..599 -> "El servicio de Gemini no está disponible temporalmente (${response.status.value}). Intenta nuevamente."
                else -> "Error HTTP ${response.status.value}: ${apiErrorMessage ?: rawBody.take(180)}"
            }
            throw GeminiApiException(friendlyError)
        }

        val parsedResponse = try {
            json.decodeFromString(GeminiGenerateContentResponse.serializer(), rawBody)
        } catch (e: Exception) {
            throw GeminiApiException("No se pudo leer la respuesta de Gemini.", e)
        }

        parsedResponse.promptFeedback?.blockReason?.let { reason ->
            throw GeminiApiException("La respuesta fue bloqueada por filtros de seguridad ($reason).")
        }

        val parts = parsedResponse.candidates
            ?.firstOrNull()
            ?.content
            ?.parts
            .orEmpty()

        // Ignorar bloques internos de razonamiento ("thought": true) en modelos Gemini 2.5 / 3.x
        val candidateText = parts
            .filter { it.thought != true }
            .lastOrNull { !it.text.isNullOrBlank() }
            ?.text
            ?.trim()
            ?: parts.lastOrNull { !it.text.isNullOrBlank() }?.text?.trim()
            ?: throw GeminiApiException("Gemini no devolvió contenido para este audio.")

        val sanitizedJson = extractJsonObject(candidateText)

        return try {
            json.decodeFromString(InterpretationResult.serializer(), sanitizedJson)
        } catch (e: Exception) {
            throw GeminiApiException("Formato JSON inesperado recibido desde Gemini.", e)
        }
    }

    private fun extractApiErrorMessage(rawBody: String): String? {
        return runCatching {
            json.decodeFromString(GeminiErrorEnvelope.serializer(), rawBody).error?.message
        }.getOrNull()
    }

    private fun extractJsonObject(rawText: String): String {
        val trimmed = rawText
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            trimmed.substring(firstBrace, lastBrace + 1)
        } else {
            trimmed
        }
    }

    private fun buildRequestPayload(
        base64Audio: String,
        sourceLanguage: LanguageOption,
        targetLanguage: LanguageOption,
        recentTurns: List<ConversationTurn>,
        autoDetectBilingual: Boolean,
        disableThinking: Boolean = true
    ): GeminiGenerateContentRequest {
        val systemPrompt = if (autoDetectBilingual) {
            buildString {
                appendLine("Eres un intérprete simultáneo bilingüe en tiempo real entre ${sourceLanguage.displayName} (${sourceLanguage.bcp47Tag}) y ${targetLanguage.displayName} (${targetLanguage.bcp47Tag}).")
                appendLine("Reglas estrictas:")
                appendLine("1. Detecta automáticamente en cuál de esos dos idiomas está hablando la persona en el audio.")
                appendLine("2. Transcribe exactamente lo dicho en 'originalTranscription' e indica el idioma detectado en 'detectedLanguage'.")
                appendLine("3. Tradúcelo SIEMPRE al idioma OPUESTO en 'translatedText' (si habló ${sourceLanguage.displayName} traduce a ${targetLanguage.displayName}; si habló ${targetLanguage.displayName} traduce a ${sourceLanguage.displayName}).")
                appendLine("4. Clasifica 'tone' con una sola etiqueta breve en español como: Casual, Formal, Urgente, Amigable, Profesional, Pregunta o Empático.")
                appendLine("5. Si el audio contiene únicamente silencio o ruido ininteligible, devuelve \"\" en 'originalTranscription' y 'translatedText', y 'Silencio' en 'tone'.")
            }
        } else {
            buildString {
                appendLine("Eres un intérprete simultáneo profesional de voz en tiempo real.")
                appendLine("Tu tarea es escuchar el clip de audio entrante, transcribir exactamente lo que dijo el hablante, detectar el tono emocional/pragmático y traducirlo de forma natural e idiomática.")
                appendLine("Reglas estrictas:")
                appendLine("1. Idioma esperado del hablante actual: ${sourceLanguage.displayName} (${sourceLanguage.bcp47Tag}).")
                appendLine("2. Idioma destino obligatorio para 'translatedText': ${targetLanguage.displayName} (${targetLanguage.nativeName}, ${targetLanguage.bcp47Tag}).")
                appendLine("3. Aprovecha los turnos previos de la conversación para mantener coherencia de nombres propios, género gramatical, nivel de formalidad (tú/usted, honoríficos) y terminología.")
                appendLine("4. Si las primeras palabras de este clip repiten exactamente el final del turno inmediato anterior (por solapamiento de subtítulos continuos), no dupliques esas palabras ya traducidas y continúa la frase con fluidez.")
                appendLine("5. Clasifica 'tone' con una sola etiqueta breve en español como: Casual, Formal, Urgente, Amigable, Profesional, Pregunta, Empático o Entusiasta.")
                appendLine("6. Si el audio contiene únicamente silencio, ruido blanco o es ininteligible sin palabras reales, devuelve cadenas vacías \"\" en 'originalTranscription' y 'translatedText', y 'Silencio' en 'tone'.")
            }
        }

        val contents = buildList {
            recentTurns.forEach { turn ->
                add(
                    GeminiContent(
                        role = "user",
                        parts = listOf(
                            GeminiPart(
                                text = "[Contexto previo (${turn.sourceLanguage.displayName} -> ${turn.targetLanguage.displayName})]: ${turn.originalTranscription}"
                            )
                        )
                    )
                )
                val previousModelOutput = json.encodeToString(
                    InterpretationResult.serializer(),
                    InterpretationResult(
                        detectedLanguage = turn.detectedLanguage,
                        originalTranscription = turn.originalTranscription,
                        translatedText = turn.translatedText,
                        tone = turn.tone
                    )
                )
                add(
                    GeminiContent(
                        role = "model",
                        parts = listOf(GeminiPart(text = previousModelOutput))
                    )
                )
            }

            val userPromptText = if (autoDetectBilingual) {
                "Detecta si este audio está en ${sourceLanguage.displayName} o ${targetLanguage.displayName}, transcríbelo y tradúcelo al idioma opuesto respetando el esquema JSON requerido."
            } else {
                "Transcribe este audio (hablante de ${sourceLanguage.displayName}) y tradúcelo al ${targetLanguage.displayName} (${targetLanguage.nativeName}) respetando el esquema JSON requerido."
            }

            add(
                GeminiContent(
                    role = "user",
                    parts = listOf(
                        GeminiPart(text = userPromptText),
                        GeminiPart(
                            inlineData = GeminiInlineData(
                                mimeType = AUDIO_WAV_MIME_TYPE,
                                data = base64Audio
                            )
                        )
                    )
                )
            )
        }

        return GeminiGenerateContentRequest(
            systemInstruction = GeminiSystemInstruction(
                parts = listOf(GeminiPart(text = systemPrompt))
            ),
            contents = contents,
            generationConfig = GeminiGenerationConfig(
                temperature = 0.15,
                responseMimeType = "application/json",
                responseSchema = GeminiResponseSchemas.interpretationResultSchema,
                thinkingConfig = if (disableThinking) GeminiThinkingConfig(thinkingBudget = 0) else null
            )
        )
    }
}
