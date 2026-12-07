package org.example.project.presentation

import org.example.project.domain.model.SpeakerSide

sealed interface InterpreterUiState {
    data object Idle : InterpreterUiState
    data class Recording(
        val speaker: SpeakerSide,
        val isOpenToBothSpeakers: Boolean = false
    ) : InterpreterUiState
    data object Processing : InterpreterUiState
    data object Speaking : InterpreterUiState
    data class Error(val message: String) : InterpreterUiState
}
