package org.example.project.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.SpeakerSide
import org.example.project.presentation.InterpreterControlsState
import org.example.project.presentation.InterpreterUiState
import org.example.project.presentation.theme.JTraductorPalette
import org.example.project.presentation.ui.components.AppIcons
import org.example.project.presentation.ui.components.DualLanguageSelector
import org.example.project.presentation.ui.components.FaceToFacePartnerCard

@Composable
fun FaceToFaceScreen(
    uiState: InterpreterUiState,
    controlsState: InterpreterControlsState,
    conversationHistory: List<ConversationTurn>,
    liveAmplitude: Float,
    elapsedRecordingMillis: Long,
    onSelectLanguageA: (LanguageOption) -> Unit,
    onSelectLanguageB: (LanguageOption) -> Unit,
    onSwapLanguages: () -> Unit,
    onTapToggleMic: (SpeakerSide) -> Unit,
    onStopContinuousLoop: () -> Unit,
    onReplayTurn: (ConversationTurn) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestTurn = conversationHistory.lastOrNull()
    val selectorsEnabled = uiState !is InterpreterUiState.Recording &&
        uiState !is InterpreterUiState.Processing
    val isSessionActive = controlsState.isContinuousLoopEnabled ||
        uiState is InterpreterUiState.Recording ||
        uiState is InterpreterUiState.Processing ||
        uiState is InterpreterUiState.Speaking

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FaceToFacePartnerCard(
            speaker = SpeakerSide.SPEAKER_B,
            partnerLanguage = controlsState.languageB,
            otherLanguage = controlsState.languageA,
            latestTurnForPartner = latestTurn,
            uiState = uiState,
            silenceProgress = controlsState.silenceAutoSendProgress,
            liveAmplitude = liveAmplitude,
            elapsedRecordingMillis = elapsedRecordingMillis,
            rotated180 = true,
            onTapToggle = { onTapToggleMic(SpeakerSide.SPEAKER_B) },
            onReplayLatest = onReplayTurn,
            modifier = Modifier.weight(1f)
        )

        // Barra central fija y compacta: idiomas en una fila + estado/botón Detener sin mover el layout
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DualLanguageSelector(
                languageA = controlsState.languageA,
                languageB = controlsState.languageB,
                availableLanguages = controlsState.availableLanguages,
                enabled = selectorsEnabled,
                onSelectLanguageA = onSelectLanguageA,
                onSelectLanguageB = onSelectLanguageB,
                onSwapLanguages = onSwapLanguages,
                compact = true,
                modifier = Modifier.weight(1f)
            )

            if (isSessionActive) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onStopContinuousLoop),
                    shape = RoundedCornerShape(18.dp),
                    color = JTraductorPalette.RecordingCoral,
                    border = BorderStroke(1.dp, JTraductorPalette.RecordingCoral)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.Stop,
                            contentDescription = "Detener",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (controlsState.isTranslatingLiveChunk) "Traduciendo" else "Detener",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        FaceToFacePartnerCard(
            speaker = SpeakerSide.SPEAKER_A,
            partnerLanguage = controlsState.languageA,
            otherLanguage = controlsState.languageB,
            latestTurnForPartner = latestTurn,
            uiState = uiState,
            silenceProgress = controlsState.silenceAutoSendProgress,
            liveAmplitude = liveAmplitude,
            elapsedRecordingMillis = elapsedRecordingMillis,
            rotated180 = false,
            onTapToggle = { onTapToggleMic(SpeakerSide.SPEAKER_A) },
            onReplayLatest = onReplayTurn,
            modifier = Modifier.weight(1f)
        )
    }
}
