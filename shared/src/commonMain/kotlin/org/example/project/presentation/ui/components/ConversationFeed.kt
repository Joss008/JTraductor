package org.example.project.presentation.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.SpeakerSide
import org.example.project.presentation.theme.JTraductorPalette

/**
 * Contenedor blanco limpio estilo "Cola de atención / Evaluaciones recientes" de las referencias.
 */
@Composable
fun ConversationFeed(
    turns: List<ConversationTurn>,
    activeSpeakingTurnId: String?,
    languageA: LanguageOption,
    languageB: LanguageOption,
    isDesktop: Boolean,
    isAndroid: Boolean,
    onReplayTurn: (ConversationTurn) -> Unit,
    onClearConversation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    LaunchedEffect(turns.size) {
        if (turns.isNotEmpty()) {
            listState.animateScrollToItem(turns.lastIndex)
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        shape = RoundedCornerShape(24.dp),
        color = JTraductorPalette.SurfaceDark,
        border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Conversación en vivo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = JTraductorPalette.TextPrimary
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (turns.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onClearConversation),
                            shape = RoundedCornerShape(999.dp),
                            color = JTraductorPalette.SurfaceElevated,
                            border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.DeleteSweep,
                                    contentDescription = "Limpiar conversación",
                                    tint = JTraductorPalette.TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Limpiar",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = JTraductorPalette.TextSecondary
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "${languageA.displayName} ⇄ ${languageB.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = JTraductorPalette.TextMuted
                        )
                    }
                }
            }

            if (turns.isEmpty()) {
                EmptyConversationPlaceholder(
                    languageA = languageA,
                    languageB = languageB,
                    isDesktop = isDesktop,
                    isAndroid = isAndroid,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = turns,
                        key = { it.id }
                    ) { turn ->
                        ConversationRowCard(
                            turn = turn,
                            isCurrentlySpeaking = activeSpeakingTurnId == turn.id,
                            onReplayClick = { onReplayTurn(turn) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyConversationPlaceholder(
    languageA: LanguageOption,
    languageB: LanguageOption,
    isDesktop: Boolean,
    isAndroid: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier.size(54.dp),
                shape = CircleShape,
                color = JTraductorPalette.SurfaceGlass
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.Mic,
                        contentDescription = null,
                        tint = JTraductorPalette.CobaltTop,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Text(
                text = "Aún no hay intervenciones",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = JTraductorPalette.TextPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Presiona uno de los micrófonos para hablar en ${languageA.displayName} o ${languageB.displayName}.",
                style = MaterialTheme.typography.bodyMedium,
                color = JTraductorPalette.TextSecondary,
                textAlign = TextAlign.Center
            )

            val shortcutText = when {
                isDesktop -> "Atajos: Espacio (${languageA.displayName}) · Shift (${languageB.displayName})"
                isAndroid -> "Activa 'Cara a Cara' en el menú para conversar frente a frente"
                else -> null
            }
            if (shortcutText != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = JTraductorPalette.SurfaceGlass
                ) {
                    Text(
                        text = shortcutText,
                        style = MaterialTheme.typography.labelMedium,
                        color = JTraductorPalette.CobaltTop,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

/**
 * Fila limpia estilo tarjetas de lista de las imágenes de referencia:
 * [01] [Badge Idioma] [Traducción destacada + original] [Píldora Tono] [Botón Audio]
 */
@Composable
fun ConversationRowCard(
    turn: ConversationTurn,
    isCurrentlySpeaking: Boolean,
    onReplayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSpeakerA = turn.speaker == SpeakerSide.SPEAKER_A
    val accentColor = if (isSpeakerA) JTraductorPalette.SpeakerAPrimary else JTraductorPalette.SpeakerBPrimary
    val iconBg = if (isSpeakerA) JTraductorPalette.SpeakerAContainer else JTraductorPalette.SpeakerBContainer

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = JTraductorPalette.SurfaceElevated,
        border = BorderStroke(
            width = if (isCurrentlySpeaking) 1.5.dp else 1.dp,
            color = if (isCurrentlySpeaking) {
                JTraductorPalette.SpeakingEmerald
            } else {
                JTraductorPalette.SurfaceCardBorder
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Número de turno (01, 02...)
            Text(
                text = turn.sequenceNumber.toString().padStart(2, '0'),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = JTraductorPalette.TextMuted
            )

            // Badge cuadrado de idioma origen -> destino
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = iconBg
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = turn.sourceLanguage.badgeCode,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor
                    )
                }
            }

            // Contenido principal: traducción en negrita arriba, original debajo
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = turn.translatedText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = JTraductorPalette.TextPrimary
                )
                Text(
                    text = "${turn.sourceLanguage.displayName} → ${turn.targetLanguage.displayName}: ${turn.originalTranscription}",
                    style = MaterialTheme.typography.bodySmall,
                    color = JTraductorPalette.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Píldora de tono
            ToneBadge(tone = turn.tone)

            // Botón de reproducir audio
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onReplayClick),
                shape = RoundedCornerShape(999.dp),
                color = if (isCurrentlySpeaking) {
                    JTraductorPalette.SpeakingContainer
                } else {
                    JTraductorPalette.SurfaceDark
                },
                border = BorderStroke(
                    1.dp,
                    if (isCurrentlySpeaking) {
                        JTraductorPalette.SpeakingEmerald
                    } else {
                        JTraductorPalette.SurfaceCardBorder
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isCurrentlySpeaking) AppIcons.Stop else AppIcons.VolumeUp,
                        contentDescription = "Escuchar traducción",
                        tint = if (isCurrentlySpeaking) {
                            JTraductorPalette.SpeakingEmerald
                        } else {
                            accentColor
                        },
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (isCurrentlySpeaking) "Parar" else "Oír",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isCurrentlySpeaking) {
                            JTraductorPalette.SpeakingEmerald
                        } else {
                            JTraductorPalette.TextPrimary
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ToneBadge(tone: String) {
    val normalized = tone.lowercase()
    val (bgColor, textColor) = when {
        normalized.contains("urgent") ->
            JTraductorPalette.RecordingContainer to JTraductorPalette.RecordingCoral
        normalized.contains("formal") || normalized.contains("profesional") ->
            JTraductorPalette.SpeakerBContainer to JTraductorPalette.SpeakerBPrimary
        normalized.contains("amig") || normalized.contains("entusias") ->
            JTraductorPalette.SpeakingContainer to JTraductorPalette.SpeakingEmerald
        normalized.contains("pregunt") ->
            JTraductorPalette.ProcessingContainer to JTraductorPalette.ProcessingAmber
        else ->
            JTraductorPalette.SpeakerAContainer to JTraductorPalette.SpeakerAPrimary
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor
    ) {
        Text(
            text = tone,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
