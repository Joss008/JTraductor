package org.example.project.presentation.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.SpeakerSide
import org.example.project.presentation.InterpreterUiState
import org.example.project.presentation.theme.JTraductorPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

fun formatRecordingElapsed(elapsedMs: Long, includeTenths: Boolean = true): String {
    val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val tenths = (elapsedMs % 1000L) / 100L
    val mm = minutes.toString().padStart(2, '0')
    val ss = seconds.toString().padStart(2, '0')
    return if (includeTenths) "$mm:$ss.$tenths" else "$mm:$ss"
}

@Composable
fun rememberRecordingElapsedMillis(uiState: InterpreterUiState): Long {
    var elapsedMs by remember { mutableLongStateOf(0L) }
    val isRecording = uiState is InterpreterUiState.Recording

    LaunchedEffect(isRecording, (uiState as? InterpreterUiState.Recording)?.speaker) {
        if (isRecording) {
            elapsedMs = 0L
            while (true) {
                delay(100L)
                elapsedMs += 100L
            }
        } else {
            elapsedMs = 0L
        }
    }
    return elapsedMs
}

@Composable
fun AnimatedVoiceWaveform(
    uiState: InterpreterUiState,
    liveAmplitude: Float,
    onDarkSurface: Boolean = true,
    barCount: Int = 28,
    height: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val history = remember {
        mutableStateListOf<Float>().apply {
            repeat(barCount) { add(0.08f) }
        }
    }

    val isRecording = uiState is InterpreterUiState.Recording
    val isSpeaking = uiState is InterpreterUiState.Speaking
    val isProcessing = uiState is InterpreterUiState.Processing

    LaunchedEffect(isRecording, liveAmplitude) {
        if (isRecording) {
            while (true) {
                val clamped = liveAmplitude.coerceIn(0f, 1f)
                if (history.size >= barCount) {
                    history.removeAt(0)
                }
                history.add(clamped)
                delay(45L)
            }
        } else {
            for (i in history.indices) {
                history[i] = 0.08f
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition()
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    val topColor by animateColorAsState(
        targetValue = when {
            isRecording -> Color(0xFFFFD1DC)
            isSpeaking -> Color(0xFFA7F3D0)
            isProcessing -> Color(0xFFFDE68A)
            onDarkSurface -> Color.White.copy(alpha = 0.88f)
            else -> JTraductorPalette.CobaltAccent
        },
        animationSpec = tween(250)
    )

    val bottomColor by animateColorAsState(
        targetValue = when {
            isRecording -> Color(0xFFFF8FA3)
            isSpeaking -> Color(0xFF34D399)
            isProcessing -> Color(0xFFFBBF24)
            onDarkSurface -> Color.White.copy(alpha = 0.42f)
            else -> JTraductorPalette.SpeakerBPrimary
        },
        animationSpec = tween(250)
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val totalWidth = size.width
        val totalHeight = size.height
        if (totalWidth <= 0f || totalHeight <= 0f) return@Canvas

        val spacingRatio = 0.44f
        val barWidth = (totalWidth / (barCount + (barCount - 1) * spacingRatio)).coerceIn(3f, 10f)
        val gap = barWidth * spacingRatio
        val contentWidth = barCount * barWidth + (barCount - 1) * gap
        val startX = (totalWidth - contentWidth) / 2f
        val centerIndex = (barCount - 1) / 2f

        val barBrush = Brush.verticalGradient(colors = listOf(topColor, bottomColor))

        for (i in 0 until barCount) {
            val distanceFromCenter = abs(i - centerIndex) / centerIndex.coerceAtLeast(1f)
            val envelope = (1f - (distanceFromCenter * distanceFromCenter * 0.65f)).coerceIn(0.24f, 1f)

            val rawLevel = when {
                isRecording -> {
                    val histSample = history.getOrElse(i) { liveAmplitude }
                    val liveBoost = maxOf(histSample, liveAmplitude * 0.85f)
                    val harmonic = (sin(phase * 2.2f + i * 0.55f) * 0.5f + 0.5f)
                    val baseFloor = 0.16f + harmonic * 0.12f
                    ((baseFloor + liveBoost * (0.55f + harmonic * 0.45f)) * envelope).coerceIn(0.12f, 1f)
                }
                isSpeaking -> {
                    val wave1 = sin(phase * 2.4f + i * 0.45f) * 0.5f + 0.5f
                    val wave2 = sin(phase * 1.3f - i * 0.3f) * 0.5f + 0.5f
                    ((0.20f + (wave1 * 0.50f + wave2 * 0.30f)) * envelope).coerceIn(0.14f, 0.95f)
                }
                isProcessing -> {
                    val shimmer = sin(phase * 2.0f - i * 0.35f) * 0.5f + 0.5f
                    (0.16f + shimmer * 0.40f * envelope).coerceIn(0.12f, 0.68f)
                }
                else -> {
                    val idleBreath = sin(phase + i * 0.32f) * 0.5f + 0.5f
                    (0.14f + idleBreath * 0.10f * envelope).coerceIn(0.10f, 0.28f)
                }
            }

            val barHeight = (totalHeight * rawLevel).coerceAtLeast(barWidth)
            val x = startX + i * (barWidth + gap)
            val y = (totalHeight - barHeight) / 2f

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Tarjeta Hero Azul Cobalto (estilo tarjeta principal superior de las imágenes de referencia).
 */
@Composable
fun CobaltHeroVoiceCard(
    uiState: InterpreterUiState,
    elapsedMillis: Long,
    liveAmplitude: Float,
    turnCount: Int,
    isContinuousLoopEnabled: Boolean,
    languageA: LanguageOption,
    languageB: LanguageOption,
    onStopSpeaking: () -> Unit,
    onStopContinuousLoop: () -> Unit,
    onOpenMirrorMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val heroBrush = Brush.horizontalGradient(
        colors = listOf(
            JTraductorPalette.CobaltTop,
            JTraductorPalette.CobaltMid,
            JTraductorPalette.CobaltBottom
        )
    )

    val statusDotColor = when (uiState) {
        is InterpreterUiState.Recording -> Color(0xFFFF6B8B)
        is InterpreterUiState.Processing -> Color(0xFFFBBF24)
        is InterpreterUiState.Speaking -> Color(0xFF34D399)
        is InterpreterUiState.Error -> Color(0xFFFF6B8B)
        is InterpreterUiState.Idle -> Color(0xFF34D399)
    }

    val pillLabel = when (uiState) {
        is InterpreterUiState.Recording -> {
            if (uiState.isOpenToBothSpeakers) {
                "Escuchando ambos (${languageA.code.uppercase()} ⇄ ${languageB.code.uppercase()}) · ${formatRecordingElapsed(elapsedMillis)}"
            } else {
                val src = if (uiState.speaker == SpeakerSide.SPEAKER_A) languageA else languageB
                "Escuchando (${src.displayName}) · ${formatRecordingElapsed(elapsedMillis)}"
            }
        }
        is InterpreterUiState.Processing -> "Traduciendo audio..."
        is InterpreterUiState.Speaking -> "Reproduciendo traducción"
        is InterpreterUiState.Error -> "Requiere atención"
        is InterpreterUiState.Idle -> "Disponible para traducir"
    }

    val heroTitle = when (uiState) {
        is InterpreterUiState.Recording -> if (uiState.isOpenToBothSpeakers) {
            "Habla cualquiera de los dos"
        } else {
            "Capturando tu voz en vivo"
        }
        is InterpreterUiState.Processing -> "Procesando interpretación..."
        is InterpreterUiState.Speaking -> "Voz traducida activa"
        else -> if (turnCount == 0) {
            "Listo para conversar"
        } else {
            "$turnCount ${if (turnCount == 1) "intervención" else "intervenciones"} en sesión"
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroBrush)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1.35f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(statusDotColor, CircleShape)
                        )
                        Text(
                            text = pillLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = if (uiState is InterpreterUiState.Recording) {
                                FontFamily.Monospace
                            } else {
                                FontFamily.Default
                            },
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }

                Text(
                    text = heroTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isContinuousLoopEnabled &&
                        (uiState is InterpreterUiState.Recording || uiState is InterpreterUiState.Speaking)
                    ) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onStopContinuousLoop),
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Stop,
                                    contentDescription = "Detener bucle",
                                    tint = JTraductorPalette.RecordingCoral,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Detener bucle",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = JTraductorPalette.RecordingCoral
                                )
                            }
                        }
                    } else if (uiState is InterpreterUiState.Speaking) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onStopSpeaking),
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Stop,
                                    contentDescription = "Detener voz",
                                    tint = JTraductorPalette.CobaltBottom,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Detener voz",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = JTraductorPalette.CobaltBottom
                                )
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenMirrorMode),
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Modo Cara a Cara →",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = JTraductorPalette.CobaltBottom
                                )
                            }
                        }
                    }
                }
            }

            // Ondas acústicas en el lateral derecho de la tarjeta Hero
            Box(
                modifier = Modifier
                    .weight(0.75f)
                    .padding(start = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedVoiceWaveform(
                    uiState = uiState,
                    liveAmplitude = liveAmplitude,
                    onDarkSurface = true,
                    barCount = 18,
                    height = 68.dp
                )
            }
        }
    }
}
