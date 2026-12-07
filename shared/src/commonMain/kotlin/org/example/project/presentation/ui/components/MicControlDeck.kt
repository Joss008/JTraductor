package org.example.project.presentation.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.SpeakerSide
import org.example.project.presentation.InterpreterUiState
import org.example.project.presentation.theme.JTraductorPalette

@Composable
fun DualMicControlDeck(
    languageA: LanguageOption,
    languageB: LanguageOption,
    uiState: InterpreterUiState,
    isContinuousLoopEnabled: Boolean,
    silenceProgress: Float,
    liveAmplitude: Float,
    elapsedRecordingMillis: Long,
    isDesktop: Boolean,
    onTapToggleMic: (SpeakerSide) -> Unit,
    onStopContinuousLoop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSessionActive = isContinuousLoopEnabled ||
        uiState is InterpreterUiState.Recording ||
        uiState is InterpreterUiState.Processing ||
        uiState is InterpreterUiState.Speaking

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnimatedVisibility(
            visible = isSessionActive && isDesktop,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            UnifiedSessionStatusBanner(
                uiState = uiState,
                languageA = languageA,
                languageB = languageB,
                onStopSession = onStopContinuousLoop
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SpeakerMicButtonCard(
                speaker = SpeakerSide.SPEAKER_A,
                sourceLanguage = languageA,
                targetLanguage = languageB,
                accentColor = JTraductorPalette.SpeakerAPrimary,
                accentGlow = JTraductorPalette.SpeakerAGlow,
                uiState = uiState,
                silenceProgress = silenceProgress,
                liveAmplitude = liveAmplitude,
                elapsedRecordingMillis = elapsedRecordingMillis,
                desktopKeycap = if (isDesktop) "Espacio" else null,
                onTapToggle = { onTapToggleMic(SpeakerSide.SPEAKER_A) },
                modifier = Modifier.weight(1f)
            )

            SpeakerMicButtonCard(
                speaker = SpeakerSide.SPEAKER_B,
                sourceLanguage = languageB,
                targetLanguage = languageA,
                accentColor = JTraductorPalette.SpeakerBPrimary,
                accentGlow = JTraductorPalette.SpeakerBGlow,
                uiState = uiState,
                silenceProgress = silenceProgress,
                liveAmplitude = liveAmplitude,
                elapsedRecordingMillis = elapsedRecordingMillis,
                desktopKeycap = if (isDesktop) "Shift" else null,
                onTapToggle = { onTapToggleMic(SpeakerSide.SPEAKER_B) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Barra compacta del único modo conversacional continuo:
 * indica si está escuchando a ambos hablantes, traduciendo o reproduciendo voz, con botón directo para detener.
 */
@Composable
fun UnifiedSessionStatusBanner(
    uiState: InterpreterUiState,
    languageA: LanguageOption,
    languageB: LanguageOption,
    onStopSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOpenToBoth = (uiState as? InterpreterUiState.Recording)?.isOpenToBothSpeakers == true
    val statusText = when (uiState) {
        is InterpreterUiState.Recording -> if (isOpenToBoth) {
            "Conversación abierta (${languageA.displayName} ⇄ ${languageB.displayName}) · Habla cualquiera de los dos"
        } else {
            val lang = if (uiState.speaker == SpeakerSide.SPEAKER_A) languageA else languageB
            "Escuchando en ${lang.displayName} · Luego cualquiera de los dos podrá hablar"
        }
        is InterpreterUiState.Processing -> "Traduciendo intervención..."
        is InterpreterUiState.Speaking -> "Reproduciendo traducción · Al terminar queda abierto para ambos"
        else -> "Sesión conversacional activa"
    }

    val dotColor = when (uiState) {
        is InterpreterUiState.Recording -> if (isOpenToBoth) JTraductorPalette.SpeakingEmerald else JTraductorPalette.RecordingCoral
        is InterpreterUiState.Processing -> Color(0xFFF59E0B)
        else -> JTraductorPalette.SpeakingEmerald
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = JTraductorPalette.SurfaceDark,
        border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(dotColor, CircleShape)
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = JTraductorPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onStopSession),
                shape = RoundedCornerShape(999.dp),
                color = JTraductorPalette.RecordingCoral
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Stop,
                        contentDescription = "Detener conversación",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Detener",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun SpeakerMicButtonCard(
    speaker: SpeakerSide,
    sourceLanguage: LanguageOption,
    targetLanguage: LanguageOption,
    accentColor: Color,
    accentGlow: Color,
    uiState: InterpreterUiState,
    silenceProgress: Float,
    liveAmplitude: Float,
    elapsedRecordingMillis: Long,
    desktopKeycap: String?,
    onTapToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOpenToBoth = (uiState as? InterpreterUiState.Recording)?.isOpenToBothSpeakers == true
    val isThisRecording = uiState is InterpreterUiState.Recording &&
        (isOpenToBoth || uiState.speaker == speaker)
    val isOtherBusy = (uiState is InterpreterUiState.Recording && !isOpenToBoth && uiState.speaker != speaker) ||
        uiState is InterpreterUiState.Processing

    val activeHighlightColor = if (isOpenToBoth) {
        accentColor
    } else {
        JTraductorPalette.RecordingCoral
    }

    val orbScale by animateFloatAsState(
        targetValue = if (isThisRecording) 1.06f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        )
    )

    val haloExpansion by animateFloatAsState(
        targetValue = if (isThisRecording) liveAmplitude.coerceIn(0.08f, 1f) else 0f,
        animationSpec = tween(durationMillis = 70)
    )

    val infiniteBreath = rememberInfiniteTransition()
    val breathWave by infiniteBreath.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    val borderStrokeColor by animateColorAsState(
        targetValue = when {
            isThisRecording -> activeHighlightColor
            isOtherBusy -> JTraductorPalette.SurfaceCardBorder
            else -> accentColor.copy(alpha = 0.35f)
        },
        animationSpec = tween(200)
    )

    val containerBg = when {
        isThisRecording && isOpenToBoth -> accentColor.copy(alpha = 0.08f)
        isThisRecording -> JTraductorPalette.RecordingContainer
        else -> JTraductorPalette.SurfaceDark
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .then(if (isOtherBusy) Modifier else Modifier.clickable { onTapToggle() }),
        shape = RoundedCornerShape(22.dp),
        color = containerBg,
        border = BorderStroke(if (isThisRecording) 1.8.dp else 1.dp, borderStrokeColor),
        shadowElevation = if (isThisRecording) 3.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Orbe de micrófono con anillos sonar reactivos
            Box(
                modifier = Modifier.size(60.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(60.dp)) {
                    val centerRadius = size.minDimension / 2f
                    if (isThisRecording) {
                        val outerRadius = centerRadius * (0.76f + haloExpansion * 0.24f) * breathWave
                        val midRadius = centerRadius * (0.64f + haloExpansion * 0.18f)
                        drawCircle(
                            color = activeHighlightColor.copy(alpha = 0.16f),
                            radius = outerRadius.coerceAtMost(centerRadius)
                        )
                        drawCircle(
                            color = activeHighlightColor.copy(alpha = 0.28f),
                            radius = midRadius.coerceAtMost(centerRadius * 0.92f)
                        )
                    } else if (!isOtherBusy) {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.10f),
                            radius = centerRadius * 0.82f
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .scale(orbScale)
                        .clip(CircleShape)
                        .background(
                            brush = when {
                                isThisRecording && !isOpenToBoth -> Brush.radialGradient(
                                    colors = listOf(
                                        JTraductorPalette.RecordingGlow,
                                        JTraductorPalette.RecordingCoral
                                    )
                                )
                                isOtherBusy -> Brush.linearGradient(
                                    colors = listOf(
                                        JTraductorPalette.SurfaceCardBorder,
                                        JTraductorPalette.SurfaceElevated
                                    )
                                )
                                else -> Brush.linearGradient(
                                    colors = listOf(accentColor, accentGlow)
                                )
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Mic,
                        contentDescription = "Hablar en ${sourceLanguage.displayName}",
                        tint = if (isOtherBusy) JTraductorPalette.TextMuted else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = sourceLanguage.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isThisRecording -> activeHighlightColor
                            isOtherBusy -> JTraductorPalette.TextMuted
                            else -> JTraductorPalette.TextPrimary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (isThisRecording && !isOpenToBoth) {
                        Text(
                            text = formatRecordingElapsed(elapsedRecordingMillis),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = activeHighlightColor
                        )
                    } else if (isOpenToBoth) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accentColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Listo",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else if (desktopKeycap != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = JTraductorPalette.SurfaceElevated,
                            border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder)
                        ) {
                            Text(
                                text = desktopKeycap,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                val hint = when {
                    isThisRecording && silenceProgress > 0.05f ->
                        "Pausa detectada · traduciendo..."
                    isThisRecording && isOpenToBoth ->
                        "Habla en ${sourceLanguage.displayName} · auto-traduce al pausar"
                    isThisRecording ->
                        "Escuchando... haz una breve pausa para traducir"
                    uiState is InterpreterUiState.Processing ->
                        "Traduciendo..."
                    uiState is InterpreterUiState.Speaking ->
                        "Toca para saltar voz y hablar ahora"
                    else ->
                        "Toca para iniciar (${sourceLanguage.displayName} → ${targetLanguage.displayName})"
                }

                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isThisRecording) activeHighlightColor else JTraductorPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (isThisRecording && silenceProgress > 0.02f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(activeHighlightColor.copy(alpha = 0.20f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(silenceProgress.coerceIn(0f, 1f))
                                .height(4.dp)
                                .background(activeHighlightColor)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tarjeta cara a cara (Modo Espejo 180° para dos personas frente a frente) con un único modo conversacional.
 */
@Composable
fun FaceToFacePartnerCard(
    speaker: SpeakerSide,
    partnerLanguage: LanguageOption,
    otherLanguage: LanguageOption,
    latestTurnForPartner: ConversationTurn?,
    uiState: InterpreterUiState,
    silenceProgress: Float,
    liveAmplitude: Float,
    elapsedRecordingMillis: Long,
    rotated180: Boolean,
    onTapToggle: () -> Unit,
    onReplayLatest: (ConversationTurn) -> Unit,
    modifier: Modifier = Modifier
) {
    val isSpeakerA = speaker == SpeakerSide.SPEAKER_A
    val accentColor = if (isSpeakerA) JTraductorPalette.SpeakerAPrimary else JTraductorPalette.SpeakerBPrimary
    val accentGlow = if (isSpeakerA) JTraductorPalette.SpeakerAGlow else JTraductorPalette.SpeakerBGlow

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                rotationZ = if (rotated180) 180f else 0f
            },
        shape = RoundedCornerShape(24.dp),
        color = JTraductorPalette.SurfaceDark,
        border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            color = accentColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = partnerLanguage.nativeName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        if (latestTurnForPartner != null) {
                            ToneBadge(tone = latestTurnForPartner.tone)
                        }
                    }

                    if (latestTurnForPartner != null) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onReplayLatest(latestTurnForPartner) },
                            shape = RoundedCornerShape(999.dp),
                            color = JTraductorPalette.SurfaceElevated,
                            border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.VolumeUp,
                                    contentDescription = "Escuchar",
                                    tint = accentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Oír",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = JTraductorPalette.TextPrimary
                                )
                            }
                        }
                    }
                }

                if (latestTurnForPartner != null) {
                    val primaryText = if (latestTurnForPartner.targetLanguage.code == partnerLanguage.code) {
                        latestTurnForPartner.translatedText
                    } else {
                        latestTurnForPartner.originalTranscription
                    }
                    val secondaryText = if (latestTurnForPartner.targetLanguage.code == partnerLanguage.code) {
                        latestTurnForPartner.originalTranscription
                    } else {
                        latestTurnForPartner.translatedText
                    }

                    Text(
                        text = primaryText,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = JTraductorPalette.TextPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = secondaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = JTraductorPalette.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "Toca abajo para iniciar la conversación fluida en ${partnerLanguage.displayName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = JTraductorPalette.TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            SpeakerMicButtonCard(
                speaker = speaker,
                sourceLanguage = partnerLanguage,
                targetLanguage = otherLanguage,
                accentColor = accentColor,
                accentGlow = accentGlow,
                uiState = uiState,
                silenceProgress = silenceProgress,
                liveAmplitude = liveAmplitude,
                elapsedRecordingMillis = elapsedRecordingMillis,
                desktopKeycap = null,
                onTapToggle = onTapToggle
            )
        }
    }
}
