package org.example.project

import kotlinx.serialization.json.Json
import org.example.project.data.remote.GeminiContent
import org.example.project.data.remote.GeminiGenerateContentRequest
import org.example.project.data.remote.GeminiGenerateContentResponse
import org.example.project.data.remote.GeminiGenerationConfig
import org.example.project.data.remote.GeminiInlineData
import org.example.project.data.remote.GeminiModelsListResponse
import org.example.project.data.remote.GeminiPart
import org.example.project.data.remote.GeminiResponseSchemas
import org.example.project.domain.model.InterpretationResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GeminiSerializationTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Test
    fun serializesRequestWithWavInlineDataAndStrictResponseSchema() {
        val req = GeminiGenerateContentRequest(
            contents = listOf(
                GeminiContent(
                    role = "user",
                    parts = listOf(
                        GeminiPart(text = "Traduce este audio"),
                        GeminiPart(inlineData = GeminiInlineData(mimeType = "audio/wav", data = "UklGRg=="))
                    )
                )
            ),
            generationConfig = GeminiGenerationConfig(
                responseMimeType = "application/json",
                responseSchema = GeminiResponseSchemas.interpretationResultSchema
            )
        )

        val encoded = json.encodeToString(GeminiGenerateContentRequest.serializer(), req)
        assertTrue(encoded.contains("\"mimeType\":\"audio/wav\""))
        assertTrue(encoded.contains("\"responseMimeType\":\"application/json\""))
        assertTrue(encoded.contains("\"originalTranscription\""))
        assertTrue(encoded.contains("\"translatedText\""))
    }

    @Test
    fun ignoresThoughtPartsAndExtractsStructuredJson() {
        val rawResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "role": "model",
                    "parts": [
                      {
                        "thought": true,
                        "text": "Reasoning about spoken Spanish audio..."
                      },
                      {
                        "text": "{\"detectedLanguage\":\"Español\",\"originalTranscription\":\"Buenos días\",\"translatedText\":\"Good morning\",\"tone\":\"Amigable\"}"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = json.decodeFromString(GeminiGenerateContentResponse.serializer(), rawResponse)
        val jsonText = parsed.candidates?.firstOrNull()?.content?.parts
            ?.filter { it.thought != true }
            ?.lastOrNull { !it.text.isNullOrBlank() }
            ?.text!!

        val result = json.decodeFromString(InterpretationResult.serializer(), jsonText)
        assertEquals("Good morning", result.translatedText)
        assertEquals("Amigable", result.tone)
    }

    @Test
    fun parsesModelsListForDynamicDiscovery() {
        val modelsJson = """
            {
              "models": [
                {
                  "name": "models/gemini-3.8-flash",
                  "supportedGenerationMethods": ["generateContent", "countTokens"]
                }
              ]
            }
        """.trimIndent()

        val parsed = json.decodeFromString(GeminiModelsListResponse.serializer(), modelsJson)
        assertEquals("gemini-3.8-flash", parsed.models.first().name.removePrefix("models/"))
    }
}
