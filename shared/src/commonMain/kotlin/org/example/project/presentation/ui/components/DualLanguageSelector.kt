package org.example.project.presentation.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.example.project.domain.model.LanguageOption
import org.example.project.presentation.theme.JTraductorPalette

/**
 * Tarjeta de Idiomas estilo Bento Dashboard (acento suave verde/menta como en la referencia).
 */
@Composable
fun DualLanguageSelector(
    languageA: LanguageOption,
    languageB: LanguageOption,
    availableLanguages: List<LanguageOption>,
    enabled: Boolean,
    onSelectLanguageA: (LanguageOption) -> Unit,
    onSelectLanguageB: (LanguageOption) -> Unit,
    onSwapLanguages: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    var swapCount by remember { mutableIntStateOf(0) }
    val rotationAngle by animateFloatAsState(
        targetValue = swapCount * 180f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        )
    )

    if (compact) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = JTraductorPalette.SurfaceDark,
            border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder),
            shadowElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LanguageDropdownPill(
                    selected = languageA,
                    availableLanguages = availableLanguages,
                    accentColor = JTraductorPalette.SpeakerAPrimary,
                    enabled = enabled,
                    onSelect = onSelectLanguageA,
                    compact = true,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(enabled = enabled) {
                            swapCount++
                            onSwapLanguages()
                        },
                    shape = CircleShape,
                    color = JTraductorPalette.SpeakingContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.SwapHoriz,
                            contentDescription = "Invertir idiomas",
                            tint = JTraductorPalette.SpeakingEmerald,
                            modifier = Modifier
                                .size(17.dp)
                                .graphicsLayer { rotationZ = rotationAngle }
                        )
                    }
                }

                LanguageDropdownPill(
                    selected = languageB,
                    availableLanguages = availableLanguages,
                    accentColor = JTraductorPalette.SpeakerBPrimary,
                    enabled = enabled,
                    onSelect = onSelectLanguageB,
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        return
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = JTraductorPalette.SurfaceDark,
        border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.White,
                            Color(0xFFECFDF5)
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Idiomas de la sesión",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = JTraductorPalette.TextSecondary
                )

                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = enabled) {
                            swapCount++
                            onSwapLanguages()
                        },
                    shape = RoundedCornerShape(999.dp),
                    color = JTraductorPalette.SpeakingContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.SwapHoriz,
                            contentDescription = "Intercambiar idiomas",
                            tint = JTraductorPalette.SpeakingEmerald,
                            modifier = Modifier
                                .size(15.dp)
                                .graphicsLayer { rotationZ = rotationAngle }
                        )
                        Text(
                            text = "Invertir",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = JTraductorPalette.SpeakingEmerald
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LanguageDropdownPill(
                    selected = languageA,
                    availableLanguages = availableLanguages,
                    accentColor = JTraductorPalette.SpeakerAPrimary,
                    enabled = enabled,
                    onSelect = onSelectLanguageA,
                    modifier = Modifier.weight(1f)
                )

                LanguageDropdownPill(
                    selected = languageB,
                    availableLanguages = availableLanguages,
                    accentColor = JTraductorPalette.SpeakerBPrimary,
                    enabled = enabled,
                    onSelect = onSelectLanguageB,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LanguageDropdownPill(
    selected: LanguageOption,
    availableLanguages: List<LanguageOption>,
    accentColor: Color,
    enabled: Boolean,
    onSelect: (LanguageOption) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = enabled) { expanded = true },
            shape = RoundedCornerShape(14.dp),
            color = if (compact) JTraductorPalette.SurfaceElevated else Color.White,
            border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 6.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accentColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = selected.badgeCode,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                    Column {
                        Text(
                            text = selected.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = JTraductorPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!compact) {
                            Text(
                                text = selected.nativeName,
                                style = MaterialTheme.typography.labelSmall,
                                color = JTraductorPalette.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Icon(
                    imageVector = AppIcons.ChevronDown,
                    contentDescription = null,
                    tint = JTraductorPalette.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            availableLanguages.forEach { lang ->
                val isSelected = lang.code == selected.code
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = lang.badgeCode,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) accentColor else JTraductorPalette.TextSecondary
                            )
                            Column {
                                Text(
                                    text = lang.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = JTraductorPalette.TextPrimary
                                )
                                Text(
                                    text = lang.nativeName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JTraductorPalette.TextMuted
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(lang)
                    }
                )
            }
        }
    }
}
