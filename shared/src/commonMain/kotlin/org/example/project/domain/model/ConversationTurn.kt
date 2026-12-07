package org.example.project.domain.model

data class ConversationTurn(
    val id: String,
    val speaker: SpeakerSide,
    val sourceLanguage: LanguageOption,
    val targetLanguage: LanguageOption,
    val detectedLanguage: String,
    val originalTranscription: String,
    val translatedText: String,
    val tone: String,
    val sequenceNumber: Int
)
