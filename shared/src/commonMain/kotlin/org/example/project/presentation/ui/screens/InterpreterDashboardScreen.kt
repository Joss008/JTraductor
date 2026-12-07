package org.example.project.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.SpeakerSide
import org.example.project.presentation.InterpreterControlsState
import org.example.project.presentation.InterpreterUiState
import org.example.project.presentation.theme.JTraductorPalette
import org.example.project.presentation.ui.components.AppIcons
import org.example.project.presentation.ui.components.CobaltHeroVoiceCard
import org.example.project.presentation.ui.components.ConversationFeed
import org.example.project.presentation.ui.components.DualLanguageSelector
import org.example.project.presentation.ui.components.DualMicControlDeck
import org.example.project.presentation.ui.components.FloatingSettingsGearButton

@Composable
fun InterpreterDashboardScreen(
    uiState: InterpreterUiState,
    controlsState: InterpreterControlsState,
    conversationHistory: List<ConversationTurn>,
    liveAmplitude: Float,
    elapsedRecordingMillis: Long,
    isWideContent: Boolean,
    isDesktop: Boolean,
    isAndroid: Boolean,
    onSelectLanguageA: (LanguageOption) -> Unit,
    onSelectLanguageB: (LanguageOption) -> Unit,
    onSwapLanguages: () -> Unit,
    onTapToggleMic: (SpeakerSide) -> Unit,
    onReplayTurn: (ConversationTurn) -> Unit,
    onClearConversation: () -> Unit,
    onStopSpeaking: () -> Unit,
    onStopContinuousLoop: () -> Unit,
    onOpenMirrorMode: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val selectorsEnabled = uiState !is InterpreterUiState.Recording &&
        uiState !is InterpreterUiState.Processing

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (isWideContent) 14.dp else 10.dp)
    ) {
        if (isWideContent) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CobaltHeroVoiceCard(
                    uiState = uiState,
                    elapsedMillis = elapsedRecordingMillis,
                    liveAmplitude = liveAmplitude,
                    turnCount = conversationHistory.size,
                    isContinuousLoopEnabled = controlsState.isContinuousLoopEnabled,
                    languageA = controlsState.languageA,
                    languageB = controlsState.languageB,
                    onStopSpeaking = onStopSpeaking,
                    onStopContinuousLoop = onStopContinuousLoop,
                    onOpenMirrorMode = onOpenMirrorMode,
                    modifier = Modifier.weight(1.3f)
                )

                DualLanguageSelector(
                    languageA = controlsState.languageA,
                    languageB = controlsState.languageB,
                    availableLanguages = controlsState.availableLanguages,
                    enabled = selectorsEnabled,
                    onSelectLanguageA = onSelectLanguageA,
                    onSelectLanguageB = onSelectLanguageB,
                    onSwapLanguages = onSwapLanguages,
                    modifier = Modifier.weight(1.0f)
                )

                FloatingSettingsGearButton(
                    hasApiKey = controlsState.hasConfiguredApiKey,
                    onClick = onOpenSettings
                )
            }
        } else {
            // Cabecera móvil limpia y sin tarjetas repetitivas para dar máximo espacio al diálogo
            val isLive = controlsState.isContinuousLoopEnabled || uiState is InterpreterUiState.Recording
            val statusLabel = when {
                controlsState.isTranslatingLiveChunk -> "Traduciendo..."
                controlsState.activeSpeakingTurnId != null -> "Hablando..."
                uiState is InterpreterUiState.Recording && uiState.isOpenToBothSpeakers -> "Ambos activos"
                isLive -> "Escuchando"
                else -> "Listo"
            }
            val dotColor = when {
                controlsState.isTranslatingLiveChunk -> JTraductorPalette.ProcessingAmber
                isLive -> JTraductorPalette.SpeakingEmerald
                else -> JTraductorPalette.CobaltAccent
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "JTraductor",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = JTraductorPalette.TextPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = JTraductorPalette.SurfaceDark,
                        border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(dotColor, CircleShape)
                            )
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = JTraductorPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isLive) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onStopContinuousLoop),
                            shape = RoundedCornerShape(999.dp),
                            color = JTraductorPalette.RecordingCoral
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = AppIcons.Stop,
                                    contentDescription = "Detener",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Parar",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    FloatingSettingsGearButton(
                        hasApiKey = controlsState.hasConfiguredApiKey,
                        onClick = onOpenSettings
                    )
                }
            }

            DualLanguageSelector(
                languageA = controlsState.languageA,
                languageB = controlsState.languageB,
                availableLanguages = controlsState.availableLanguages,
                enabled = selectorsEnabled,
                onSelectLanguageA = onSelectLanguageA,
                onSelectLanguageB = onSelectLanguageB,
                onSwapLanguages = onSwapLanguages,
                compact = true
            )
        }

        ConversationFeed(
            turns = conversationHistory,
            activeSpeakingTurnId = controlsState.activeSpeakingTurnId,
            languageA = controlsState.languageA,
            languageB = controlsState.languageB,
            isDesktop = isDesktop,
            isAndroid = isAndroid,
            onReplayTurn = onReplayTurn,
            onClearConversation = onClearConversation,
            modifier = Modifier.weight(1f)
        )

        DualMicControlDeck(
            languageA = controlsState.languageA,
            languageB = controlsState.languageB,
            uiState = uiState,
            isContinuousLoopEnabled = controlsState.isContinuousLoopEnabled,
            silenceProgress = controlsState.silenceAutoSendProgress,
            liveAmplitude = liveAmplitude,
            elapsedRecordingMillis = elapsedRecordingMillis,
            isDesktop = isDesktop,
            onTapToggleMic = onTapToggleMic,
            onStopContinuousLoop = onStopContinuousLoop
        )
    }
}
