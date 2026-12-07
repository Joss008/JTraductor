package org.example.project.data.remote

import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.InterpretationResult
import org.example.project.domain.model.LanguageOption

/**
 * Contrato agnóstico para interpretar audio grabado y traducirlo con contexto.
 * Permite intercambiar entre llamada directa a Gemini API o un Endpoint propio con Token.
 */
interface InterpretationRemoteDataSource {
    suspend fun interpretAudio(
        apiKey: String,
        wavBytes: ByteArray,
        sourceLanguage: LanguageOption,
        targetLanguage: LanguageOption,
        recentTurns: List<ConversationTurn>,
        autoDetectBilingual: Boolean = false
    ): InterpretationResult
}
