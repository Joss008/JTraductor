package org.example.project.domain.repository

import kotlinx.coroutines.flow.StateFlow
import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.SpeakerSide

interface InterpreterRepository {
    val conversationHistory: StateFlow<List<ConversationTurn>>

    suspend fun interpretAudio(
        wavBytes: ByteArray,
        speaker: SpeakerSide,
        sourceLanguage: LanguageOption,
        targetLanguage: LanguageOption,
        autoDetectBilingual: Boolean = false,
        maxContextTurns: Int = 6,
        commitToHistory: Boolean = true
    ): Result<ConversationTurn>

    fun appendTurnToHistory(turn: ConversationTurn): ConversationTurn

    fun clearSession()
}
