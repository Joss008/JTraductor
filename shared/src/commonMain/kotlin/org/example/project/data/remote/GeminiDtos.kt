package org.example.project.data.remote

import kotlinx.serialization.Serializable

@Serializable
data class GeminiGenerateContentRequest(
    val systemInstruction: GeminiSystemInstruction? = null,
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig
)

@Serializable
data class GeminiSystemInstruction(
    val parts: List<GeminiPart>
)

@Serializable
data class GeminiContent(
    val role: String,
    val parts: List<GeminiPart>
)

@Serializable
data class GeminiPart(
    val text: String? = null,
    val inlineData: GeminiInlineData? = null,
    val thought: Boolean? = null
)

@Serializable
data class GeminiInlineData(
    val mimeType: String,
    val data: String
)

@Serializable
data class GeminiThinkingConfig(
    val thinkingBudget: Int = 0
)

@Serializable
data class GeminiGenerationConfig(
    val temperature: Double = 0.15,
    val maxOutputTokens: Int = 256,
    val responseMimeType: String = "application/json",
    val responseSchema: GeminiSchema,
    val thinkingConfig: GeminiThinkingConfig? = null
)

@Serializable
data class GeminiSchema(
    val type: String,
    val description: String? = null,
    val properties: Map<String, GeminiSchemaProperty>? = null,
    val required: List<String>? = null
)

@Serializable
data class GeminiSchemaProperty(
    val type: String,
    val description: String? = null,
    val enum: List<String>? = null
)

@Serializable
data class GeminiGenerateContentResponse(
    val candidates: List<GeminiCandidate>? = null,
    val promptFeedback: GeminiPromptFeedback? = null,
    val error: GeminiErrorDetail? = null
)

@Serializable
data class GeminiCandidate(
    val content: GeminiCandidateContent? = null,
    val finishReason: String? = null
)

@Serializable
data class GeminiCandidateContent(
    val role: String? = null,
    val parts: List<GeminiPart>? = null
)

@Serializable
data class GeminiPromptFeedback(
    val blockReason: String? = null
)

@Serializable
data class GeminiErrorEnvelope(
    val error: GeminiErrorDetail? = null
)

@Serializable
data class GeminiErrorDetail(
    val code: Int? = null,
    val message: String? = null,
    val status: String? = null
)

@Serializable
data class GeminiModelsListResponse(
    val models: List<GeminiModelInfo> = emptyList()
)

@Serializable
data class GeminiModelInfo(
    val name: String,
    val supportedGenerationMethods: List<String> = emptyList()
)

object GeminiResponseSchemas {
    val interpretationResultSchema: GeminiSchema = GeminiSchema(
        type = "OBJECT",
        description = "Resultado estructurado de transcripción, traducción contextual y análisis de tono de voz.",
        properties = mapOf(
            "detectedLanguage" to GeminiSchemaProperty(
                type = "STRING",
                description = "Idioma detectado en el audio (por ejemplo: Español, Inglés, Japonés)."
            ),
            "originalTranscription" to GeminiSchemaProperty(
                type = "STRING",
                description = "Transcripción fiel y limpia del mensaje hablado en su idioma original. Cadena vacía si solo hay silencio o ruido."
            ),
            "translatedText" to GeminiSchemaProperty(
                type = "STRING",
                description = "Traducción natural, idiomática y coherente con el contexto conversacional al idioma destino. Cadena vacía si no hubo voz."
            ),
            "tone" to GeminiSchemaProperty(
                type = "STRING",
                description = "Tono emocional o pragmático percibido en la voz (ej. Casual, Formal, Urgente, Amigable, Empático, Profesional, Pregunta)."
            )
        ),
        required = listOf(
            "detectedLanguage",
            "originalTranscription",
            "translatedText",
            "tone"
        )
    )
}
