package org.example.project.server

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.Properties

@Serializable
data class ServerTurnContextDto(
    val sourceLanguageName: String,
    val targetLanguageName: String,
    val detectedLanguage: String,
    val originalTranscription: String,
    val translatedText: String,
    val tone: String
)

@Serializable
data class ServerInterpretRequest(
    val audioBase64: String,
    val mimeType: String = "audio/wav",
    val sourceLanguageName: String,
    val sourceBcp47Tag: String,
    val targetLanguageName: String,
    val targetNativeName: String,
    val targetBcp47Tag: String,
    val autoDetectBilingual: Boolean = false,
    val recentTurns: List<ServerTurnContextDto> = emptyList(),
    val localFallbackApiKey: String? = null
)

@Serializable
data class ServerInterpretationResponse(
    val detectedLanguage: String,
    val originalTranscription: String,
    val translatedText: String,
    val tone: String
)

@Serializable
data class ServerErrorResponse(
    val error: String
)

private val serverJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
    explicitNulls = false
}

private fun loadConfigValue(envName: String, localPropName: String, default: String = ""): String {
    val envVal = System.getenv(envName)?.trim().orEmpty()
    if (envVal.isNotEmpty()) return envVal

    val candidates = listOf(File("local.properties"), File("../local.properties"))
    for (file in candidates) {
        if (file.exists()) {
            val props = Properties()
            file.inputStream().use { props.load(it) }
            val propVal = props.getProperty(localPropName, "").trim().removeSurrounding("\"")
            if (propVal.isNotEmpty()) return propVal
        }
    }
    return default
}

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val geminiApiKey = loadConfigValue("GEMINI_API_KEY", "GEMINI_API_KEY")
    val expectedAppToken = loadConfigValue("JTRADUCTOR_APP_TOKEN", "JTRADUCTOR_APP_TOKEN")

    val httpClient = HttpClient(OkHttp) {
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 20_000
            socketTimeoutMillis = 20_000
        }
    }

    val relay = ServerGeminiRelay(httpClient = httpClient, json = serverJson)

    println("JTraductor Backend Server iniciando en http://0.0.0.0:$port")
    println("Autenticación por Bearer Token: ${if (expectedAppToken.isBlank()) "DESACTIVADA (modo desarrollo abierto)" else "ACTIVADA"}")

    embeddedServer(Netty, port = port, host = "0.0.0.0") {
        install(ContentNegotiation) {
            json(serverJson)
        }
        install(CORS) {
            anyHost()
            allowHeader(HttpHeaders.ContentType)
            allowHeader(HttpHeaders.Authorization)
            allowMethod(HttpMethod.Post)
            allowMethod(HttpMethod.Get)
        }

        routing {
            get("/health") {
                call.respond(
                    HttpStatusCode.OK,
                    mapOf(
                        "status" to "ok",
                        "geminiConfigured" to geminiApiKey.isNotBlank().toString()
                    )
                )
            }

            post("/api/interpret") {
                if (expectedAppToken.isNotBlank()) {
                    val authHeader = call.request.header(HttpHeaders.Authorization).orEmpty()
                    val providedToken = authHeader.removePrefix("Bearer ").trim()
                    if (providedToken != expectedAppToken) {
                        call.respond(
                            HttpStatusCode.Unauthorized,
                            ServerErrorResponse("Token de acceso inválido o faltante.")
                        )
                        return@post
                    }
                }

                val req = try {
                    call.receive<ServerInterpretRequest>()
                } catch (e: Exception) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ServerErrorResponse("Payload inválido: ${e.message}")
                    )
                    return@post
                }

                // Preferir una clave AIza... válida si local.properties tenía un token de otro formato
                val resolvedGeminiKey = when {
                    geminiApiKey.startsWith("AIza") -> geminiApiKey
                    req.localFallbackApiKey?.startsWith("AIza") == true -> req.localFallbackApiKey
                    geminiApiKey.isNotBlank() -> geminiApiKey
                    else -> req.localFallbackApiKey.orEmpty()
                }

                if (resolvedGeminiKey.isBlank()) {
                    call.respond(
                        HttpStatusCode.ServiceUnavailable,
                        ServerErrorResponse("El servidor no tiene configurada GEMINI_API_KEY.")
                    )
                    return@post
                }

                println("[Server] /api/interpret recibido (${req.audioBase64.length} chars Base64, ${req.sourceLanguageName} -> ${req.targetLanguageName})")
                val result = relay.interpret(resolvedGeminiKey, req)
                result.fold(
                    onSuccess = { interpretation ->
                        println("[Server] Traducción OK: '${interpretation.translatedText.take(60)}'")
                        call.respond(HttpStatusCode.OK, interpretation)
                    },
                    onFailure = { err ->
                        println("[Server] Error en relay: ${err.message}")
                        val status = if (err.message?.contains("503") == true) {
                            HttpStatusCode.ServiceUnavailable
                        } else {
                            HttpStatusCode.BadGateway
                        }
                        call.respond(status, ServerErrorResponse(err.message ?: "Error procesando audio"))
                    }
                )
            }
        }
    }.start(wait = true)
}

private class ServerGeminiRelay(
    private val httpClient: HttpClient,
    private val json: Json
) {
    private val baseUrl = "https://generativelanguage.googleapis.com/v1beta"
    private val preferredModels = listOf(
        "gemini-2.5-flash-lite",
        "gemini-flash-lite-latest",
        "gemini-2.0-flash-lite",
        "gemini-flash-latest",
        "gemini-2.5-flash",
        "gemini-2.0-flash"
    )
    private var cachedModel: String? = null
    private val unavailable404Models = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val noThinkingConfigModels = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    suspend fun interpret(apiKey: String, req: ServerInterpretRequest): Result<ServerInterpretationResponse> {
        val fastPayloadJson = buildGeminiPayload(req, disableThinking = true)
        val plainPayloadJson = buildGeminiPayload(req, disableThinking = false)
        val candidates = buildList {
            cachedModel?.let { if (it !in unavailable404Models) add(it) }
            preferredModels.forEach { if (it !in this && it !in unavailable404Models) add(it) }
        }

        var lastError = "Error desconocido"
        for (model in candidates) {
            val initialPayload = if (model in noThinkingConfigModels) plainPayloadJson else fastPayloadJson
            var response = try {
                httpClient.post("$baseUrl/models/$model:generateContent") {
                    header("x-goog-api-key", apiKey)
                    setBody(TextContent(initialPayload, ContentType.Application.Json))
                }
            } catch (e: Exception) {
                println("[Server] Timeout/Red en $model: ${e.message}")
                lastError = "Timeout/Red en $model: ${e.message}"
                continue
            }
            var code = response.status.value
            var body = response.bodyAsText()

            // Si un modelo antiguo rechaza thinkingConfig (ej. "invalid argument" o "thinking"), reintentar al instante sin thinkingConfig
            if (code == 400 && model !in noThinkingConfigModels && !body.contains("API key", ignoreCase = true)) {
                noThinkingConfigModels.add(model)
                response = try {
                    httpClient.post("$baseUrl/models/$model:generateContent") {
                        header("x-goog-api-key", apiKey)
                        setBody(TextContent(plainPayloadJson, ContentType.Application.Json))
                    }
                } catch (e: Exception) {
                    lastError = "Timeout/Red en $model: ${e.message}"
                    continue
                }
                code = response.status.value
                body = response.bodyAsText()
            }

            println("[Server] Modelo $model -> HTTP $code")
            if (code == 400 && !body.contains("API key", ignoreCase = true)) {
                if (cachedModel == model) cachedModel = null
                lastError = "HTTP 400 en $model: ${body.take(120)}"
                continue
            }
            if (code == 404) {
                unavailable404Models.add(model)
                if (cachedModel == model) cachedModel = null
                lastError = "404 en $model"
                continue
            }
            if (code in setOf(429, 500, 502, 503, 504)) {
                if (cachedModel == model) cachedModel = null
                lastError = "HTTP $code en $model"
                delay(120L)
                continue
            }
            if (!response.status.isSuccess()) {
                return Result.failure(IllegalStateException("Gemini HTTP $code: ${body.take(200)}"))
            }

            val parsed = parseGeminiJson(body) ?: return Result.failure(
                IllegalStateException("Respuesta inesperada de Gemini")
            )
            cachedModel = model
            return Result.success(parsed)
        }

        // Autodescubrimiento rápido si la lista estática falló
        val modelsRes = runCatching {
            httpClient.get("$baseUrl/models") { header("x-goog-api-key", apiKey) }.bodyAsText()
        }.getOrNull()

        if (modelsRes != null) {
            val discovered = runCatching {
                json.parseToJsonElement(modelsRes).jsonObject["models"]?.jsonArray
                    ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content?.removePrefix("models/") }
                    ?.firstOrNull {
                        it !in unavailable404Models &&
                            it.contains("flash", ignoreCase = true) &&
                            !it.contains("tts", ignoreCase = true)
                    }
            }.getOrNull()

            if (discovered != null && discovered !in candidates) {
                val res = httpClient.post("$baseUrl/models/$discovered:generateContent") {
                    header("x-goog-api-key", apiKey)
                    setBody(TextContent(plainPayloadJson, ContentType.Application.Json))
                }
                if (res.status.isSuccess()) {
                    parseGeminiJson(res.bodyAsText())?.let {
                        cachedModel = discovered
                        return Result.success(it)
                    }
                }
            }
        }

        return Result.failure(IllegalStateException(lastError))
    }

    private fun parseGeminiJson(raw: String): ServerInterpretationResponse? {
        return runCatching {
            val root = json.parseToJsonElement(raw).jsonObject
            val parts = root["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?: return null
            val text = parts.filter { it.jsonObject["thought"]?.jsonPrimitive?.booleanOrNull != true }
                .lastNotNullOrNull { it.jsonObject["text"]?.jsonPrimitive?.content }
                ?: return null
            val firstBrace = text.indexOf('{')
            val lastBrace = text.lastIndexOf('}')
            val clean = if (firstBrace >= 0 && lastBrace > firstBrace) text.substring(firstBrace, lastBrace + 1) else text
            json.decodeFromString(ServerInterpretationResponse.serializer(), clean)
        }.getOrNull()
    }

    private inline fun <T, R : Any> List<T>.lastNotNullOrNull(transform: (T) -> R?): R? {
        for (i in indices.reversed()) {
            val v = transform(this[i])
            if (v != null) return v
        }
        return null
    }

    private fun buildGeminiPayload(req: ServerInterpretRequest, disableThinking: Boolean): String {
        val systemInstructionText = if (req.autoDetectBilingual) {
            """
            Eres un intérprete simultáneo bilingüe en tiempo real entre ${req.sourceLanguageName} (${req.sourceBcp47Tag}) y ${req.targetLanguageName} (${req.targetBcp47Tag}).
            1. Detecta automáticamente cuál de esos dos idiomas se habla en el audio.
            2. Transcribe exactamente lo dicho en 'originalTranscription'.
            3. Tradúcelo SIEMPRE al idioma OPUESTO en 'translatedText' (si habló ${req.sourceLanguageName} traduce a ${req.targetLanguageName}; si habló ${req.targetLanguageName} traduce a ${req.sourceLanguageName}).
            4. Clasifica 'tone' en una palabra breve en español: Casual, Formal, Urgente, Amigable, Profesional, Pregunta, Empático.
            5. Si solo hay silencio o ruido sin palabras, devuelve "" en originalTranscription y translatedText.
            """.trimIndent()
        } else {
            """
            Eres un intérprete simultáneo profesional en tiempo real.
            1. Idioma esperado del audio: ${req.sourceLanguageName} (${req.sourceBcp47Tag}).
            2. Idioma destino obligatorio para 'translatedText': ${req.targetLanguageName} (${req.targetNativeName}, ${req.targetBcp47Tag}).
            3. Mantén coherencia con los turnos previos. Si las primeras palabras del audio repiten el final exacto del turno inmediato anterior (por solapamiento en vivo), no las dupliques y continúa la oración con naturalidad.
            4. Clasifica 'tone' en una palabra breve en español: Casual, Formal, Urgente, Amigable, Profesional, Pregunta, Empático.
            5. Si solo hay silencio o ruido, devuelve "" en originalTranscription y translatedText.
            """.trimIndent()
        }

        val contentsList = buildList {
            req.recentTurns.forEach { turn ->
                add(
                    JsonObject(
                        mapOf(
                            "role" to kotlinx.serialization.json.JsonPrimitive("user"),
                            "parts" to JsonArray(
                                listOf(
                                    JsonObject(
                                        mapOf(
                                            "text" to kotlinx.serialization.json.JsonPrimitive(
                                                "[Contexto previo (${turn.sourceLanguageName} -> ${turn.targetLanguageName})]: ${turn.originalTranscription}"
                                            )
                                        )
                                    )
                                )
                            )
                        )
                    )
                )
                add(
                    JsonObject(
                        mapOf(
                            "role" to kotlinx.serialization.json.JsonPrimitive("model"),
                            "parts" to JsonArray(
                                listOf(
                                    JsonObject(
                                        mapOf(
                                            "text" to kotlinx.serialization.json.JsonPrimitive(
                                                json.encodeToString(
                                                    ServerInterpretationResponse.serializer(),
                                                    ServerInterpretationResponse(
                                                        detectedLanguage = turn.detectedLanguage,
                                                        originalTranscription = turn.originalTranscription,
                                                        translatedText = turn.translatedText,
                                                        tone = turn.tone
                                                    )
                                                )
                                            )
                                        )
                                    )
                                )
                            )
                        )
                    )
                )
            }

            add(
                JsonObject(
                    mapOf(
                        "role" to kotlinx.serialization.json.JsonPrimitive("user"),
                        "parts" to JsonArray(
                            listOf(
                                JsonObject(
                                    mapOf(
                                        "text" to kotlinx.serialization.json.JsonPrimitive(
                                            "Transcribe y traduce este audio respetando el esquema JSON."
                                        )
                                    )
                                ),
                                JsonObject(
                                    mapOf(
                                        "inlineData" to JsonObject(
                                            mapOf(
                                                "mimeType" to kotlinx.serialization.json.JsonPrimitive(req.mimeType),
                                                "data" to kotlinx.serialization.json.JsonPrimitive(req.audioBase64)
                                            )
                                        )
                                    )
                                )
                            )
                        )
                    )
                )
            )
        }

        val schemaObj = """
            {
              "type": "OBJECT",
              "properties": {
                "detectedLanguage": { "type": "STRING" },
                "originalTranscription": { "type": "STRING" },
                "translatedText": { "type": "STRING" },
                "tone": { "type": "STRING" }
              },
              "required": ["detectedLanguage", "originalTranscription", "translatedText", "tone"]
            }
        """.trimIndent()

        val genConfigFields = buildMap {
            put("temperature", kotlinx.serialization.json.JsonPrimitive(0.15))
            put("maxOutputTokens", kotlinx.serialization.json.JsonPrimitive(256))
            put("responseMimeType", kotlinx.serialization.json.JsonPrimitive("application/json"))
            put("responseSchema", json.parseToJsonElement(schemaObj))
            if (disableThinking) {
                put(
                    "thinkingConfig",
                    JsonObject(
                        mapOf("thinkingBudget" to kotlinx.serialization.json.JsonPrimitive(0))
                    )
                )
            }
        }

        val payload = JsonObject(
            mapOf(
                "systemInstruction" to JsonObject(
                    mapOf(
                        "parts" to JsonArray(
                            listOf(
                                JsonObject(
                                    mapOf("text" to kotlinx.serialization.json.JsonPrimitive(systemInstructionText))
                                )
                            )
                        )
                    )
                ),
                "contents" to JsonArray(contentsList),
                "generationConfig" to JsonObject(genConfigFields)
            )
        )
        return json.encodeToString(JsonObject.serializer(), payload)
    }
}
