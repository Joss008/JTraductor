package org.example.project.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class InterpretationResult(
    val detectedLanguage: String,
    val originalTranscription: String,
    val translatedText: String,
    val tone: String
)
