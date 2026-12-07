package org.example.project.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.LanguageOption
import org.example.project.presentation.InterpreterControlsState
import org.example.project.presentation.InterpreterUiState
import org.example.project.presentation.theme.JTraductorPalette
import org.example.project.presentation.ui.components.AnimatedVoiceWaveform
import org.example.project.presentation.ui.components.AppIcons
import org.example.project.presentation.ui.components.ConversationRowCard
import org.example.project.presentation.ui.components.DualLanguageSelector
import org.example.project.presentation.ui.components.FloatingSettingsGearButton

/**
 * Pantalla dedicada para Reuniones / Llamadas en tiempo real:
 * permite capturar el audio interno del PC (Zoom, Meet, Teams, YouTube, auriculares)
 * o el micrófono, segmentando frases al vuelo sin cortar palabras a la mitad.
 */
@Composable
fun MeetingLiveScreen(
    uiState: InterpreterUiState,
    controlsState: InterpreterControlsState,
    conversationHistory: List<ConversationTurn>,
    liveAmplitude: Float,
    isDesktop: Boolean,
    onSelectLanguageA: (LanguageOption) -> Unit,
    onSelectLanguageB: (LanguageOption) -> Unit,
    onSwapLanguages: () -> Unit,
    onSetCaptureSystemAudio: (Boolean) -> Unit,
    onToggleMeetingLive: () -> Unit,
    onToggleDesktopFloating: () -> Unit,
    onReplayTurn: (ConversationTurn) -> Unit,
    onOpenSettings: () -> Unit
) {
    val isLiveActive = controlsState.isMeetingLiveModeActive
    val isFloating = controlsState.isDesktopFloatingMode
    val useSystemAudio = isDesktop && controlsState.captureSystemAudioInMeeting
    val listState = rememberLazyListState()
    val latestTurn = conversationHistory.lastOrNull()
    val previousTurn = if (conversationHistory.size >= 2) {
        conversationHistory[conversationHistory.size - 2]
    } else {
        null
    }

    LaunchedEffect(conversationHistory.size) {
        if (conversationHistory.isNotEmpty()) {
            listState.animateScrollToItem(conversationHistory.lastIndex)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (isFloating) 8.dp else 12.dp)
    ) {
        // Cabecera compacta + acceso rápido a dirección de idiomas y modo flotante
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isFloating) "Subtítulos en Vivo" else "Modo Reunión / Llamada",
                    style = if (isFloating) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = JTraductorPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!isFloating) {
                    Text(
                        text = if (useSystemAudio) {
                            "Capturando salida de audio del PC (${controlsState.languageB.displayName} → ${controlsState.languageA.displayName})"
                        } else {
                            "Capturando micrófono en vivo (${controlsState.languageB.displayName} → ${controlsState.languageA.displayName})"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = JTraductorPalette.TextSecondary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Píldora rápida para invertir dirección del idioma incluso en ventana flotante
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = JTraductorPalette.SurfaceDark,
                    border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onSwapLanguages)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${controlsState.languageB.code.uppercase()} → ${controlsState.languageA.code.uppercase()}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = JTraductorPalette.CobaltTop
                        )
                        Icon(
                            imageVector = AppIcons.SwapHoriz,
                            contentDescription = "Invertir idiomas",
                            tint = JTraductorPalette.CobaltTop,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                if (isDesktop) {
                    OutlinedButton(
                        onClick = onToggleDesktopFloating,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isFloating) "Vista normal" else "Ventana flotante",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                if (!isFloating) {
                    FloatingSettingsGearButton(
                        hasApiKey = controlsState.hasConfiguredApiKey,
                        onClick = onOpenSettings
                    )
                }
            }
        }

        // Selector de fuente de audio en Windows Desktop: Audio interno del PC vs Micrófono
        if (isDesktop) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = JTraductorPalette.SurfaceDark,
                border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Fuente:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = JTraductorPalette.TextSecondary,
                        modifier = Modifier.padding(start = 4.dp, end = 2.dp)
                    )

                    AudioSourceChoiceChip(
                        label = if (isFloating) "Audio PC (Llamada)" else "Audio del PC (Llamada / Auriculares)",
                        icon = AppIcons.VolumeUp,
                        selected = controlsState.captureSystemAudioInMeeting,
                        onClick = { onSetCaptureSystemAudio(true) },
                        modifier = Modifier.weight(1f)
                    )

                    AudioSourceChoiceChip(
                        label = "Mi Micrófono",
                        icon = AppIcons.Mic,
                        selected = !controlsState.captureSystemAudioInMeeting,
                        onClick = { onSetCaptureSystemAudio(false) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Tarjeta Hero de Subtítulo Actual + Botón de escucha continua
        Surface(
            modifier = if (isFloating) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            } else {
                Modifier.fillMaxWidth()
            },
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            shadowElevation = 3.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = if (isLiveActive) {
                                listOf(Color(0xFF065F46), Color(0xFF064E3B))
                            } else {
                                listOf(JTraductorPalette.CobaltTop, JTraductorPalette.CobaltBottom)
                            }
                        )
                    )
                    .padding(if (isFloating) 14.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (isFloating) 8.dp else 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .background(
                                            color = if (isLiveActive) Color(0xFF34D399) else Color.White.copy(alpha = 0.7f),
                                            shape = CircleShape
                                        )
                                )
                                Text(
                                    text = when {
                                        !isLiveActive -> "En espera"
                                        useSystemAudio -> "Escuchando audio del PC"
                                        else -> "Escuchando micrófono"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }

                        if (controlsState.isTranslatingMeetingChunk) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFFBBF24).copy(alpha = 0.24f)
                            ) {
                                Text(
                                    text = "Traduciendo...",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFFDE68A),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onToggleMeetingLive,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLiveActive) JTraductorPalette.RecordingCoral else Color.White,
                            contentColor = if (isLiveActive) Color.White else JTraductorPalette.CobaltBottom
                        ),
                        contentPadding = PaddingValues(
                            horizontal = if (isFloating) 14.dp else 18.dp,
                            vertical = if (isFloating) 6.dp else 10.dp
                        ),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(
                            imageVector = if (isLiveActive) AppIcons.Stop else if (useSystemAudio) AppIcons.VolumeUp else AppIcons.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isLiveActive) "Detener" else "Iniciar en vivo",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                // Área de subtítulos en tiempo real (con línea previa tenue en modo flotante para continuidad)
                val subtitleScroll = rememberScrollState()
                LaunchedEffect(latestTurn?.id) {
                    subtitleScroll.animateScrollTo(subtitleScroll.maxValue)
                }

                Column(
                    modifier = if (isFloating) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(subtitleScroll)
                    } else {
                        Modifier.fillMaxWidth()
                    },
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isFloating && previousTurn != null) {
                        Text(
                            text = previousTurn.translatedText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = latestTurn?.translatedText
                            ?: if (useSystemAudio) {
                                "Pulsa 'Iniciar en vivo' y reproduce tu videollamada o video (incluso con auriculares) para ver subtítulos al instante."
                            } else {
                                "Pulsa 'Iniciar en vivo' para ver subtítulos continuos de lo que capte tu micrófono."
                            },
                        style = if (isFloating) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    if (latestTurn != null) {
                        Text(
                            text = latestTurn.originalTranscription,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = if (isFloating) 2 else 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                AnimatedVoiceWaveform(
                    uiState = uiState,
                    liveAmplitude = liveAmplitude,
                    onDarkSurface = true,
                    barCount = 30,
                    height = if (isFloating) 26.dp else 36.dp
                )
            }
        }

        if (!isFloating) {
            DualLanguageSelector(
                languageA = controlsState.languageA,
                languageB = controlsState.languageB,
                availableLanguages = controlsState.availableLanguages,
                enabled = true,
                onSelectLanguageA = onSelectLanguageA,
                onSelectLanguageB = onSelectLanguageB,
                onSwapLanguages = onSwapLanguages,
                compact = !isDesktop
            )

            // Transcripción en vivo acumulada
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(24.dp),
                color = JTraductorPalette.SurfaceDark,
                border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder)
            ) {
                if (conversationHistory.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Aquí aparecerá el historial continuo de frases traducidas de la llamada o video (del idioma derecho al idioma izquierdo).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JTraductorPalette.TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = conversationHistory,
                            key = { it.id }
                        ) { turn ->
                            ConversationRowCard(
                                turn = turn,
                                isCurrentlySpeaking = controlsState.activeSpeakingTurnId == turn.id,
                                onReplayClick = { onReplayTurn(turn) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioSourceChoiceChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) JTraductorPalette.CobaltTop else Color.Transparent
    val contentColor = if (selected) Color.White else JTraductorPalette.TextSecondary

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
