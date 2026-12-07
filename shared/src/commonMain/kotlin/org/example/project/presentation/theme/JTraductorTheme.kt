package org.example.project.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object JTraductorPalette {
    // Superficies claras estilo Dashboard moderno (referencia)
    val DeepBackground = Color(0xFFF1F4F9)
    val SurfaceDark = Color(0xFFFFFFFF)
    val SurfaceElevated = Color(0xFFF8FAFC)
    val SurfaceGlass = Color(0xFFEFF4FF)
    val SurfaceCardBorder = Color(0xFFE2E8F0)

    // Azul Cobalto / Real del Sidebar y Hero Card
    val CobaltTop = Color(0xFF1D4ED8)
    val CobaltMid = Color(0xFF1E3A8A)
    val CobaltBottom = Color(0xFF0F1E5C)
    val CobaltAccent = Color(0xFF2563EB)

    // Colores de Interlocutores
    val SpeakerAPrimary = Color(0xFF1D4ED8)
    val SpeakerAGlow = Color(0xFF3B82F6)
    val SpeakerAContainer = Color(0xFFDBEAFE)

    val SpeakerBPrimary = Color(0xFF7C3AED)
    val SpeakerBGlow = Color(0xFF8B5CF6)
    val SpeakerBContainer = Color(0xFFEDE9FE)

    // Estados en vivo
    val RecordingCoral = Color(0xFFE11D48)
    val RecordingGlow = Color(0xFFFB7185)
    val RecordingContainer = Color(0xFFFFE4E6)

    val SpeakingEmerald = Color(0xFF059669)
    val SpeakingContainer = Color(0xFFD1FAE5)

    val ProcessingAmber = Color(0xFFD97706)
    val ProcessingContainer = Color(0xFFFEF3C7)

    // Tipografía
    val TextPrimary = Color(0xFF0F172A)
    val TextSecondary = Color(0xFF475569)
    val TextMuted = Color(0xFF94A3B8)
}

private val LightDashboardColors = lightColorScheme(
    primary = JTraductorPalette.CobaltAccent,
    onPrimary = Color.White,
    primaryContainer = JTraductorPalette.SpeakerAContainer,
    onPrimaryContainer = JTraductorPalette.CobaltBottom,
    secondary = JTraductorPalette.SpeakerBPrimary,
    onSecondary = Color.White,
    secondaryContainer = JTraductorPalette.SpeakerBContainer,
    onSecondaryContainer = Color(0xFF3B0764),
    tertiary = JTraductorPalette.SpeakingEmerald,
    onTertiary = Color.White,
    tertiaryContainer = JTraductorPalette.SpeakingContainer,
    onTertiaryContainer = Color(0xFF064E3B),
    background = JTraductorPalette.DeepBackground,
    onBackground = JTraductorPalette.TextPrimary,
    surface = JTraductorPalette.SurfaceDark,
    onSurface = JTraductorPalette.TextPrimary,
    surfaceVariant = JTraductorPalette.SurfaceElevated,
    onSurfaceVariant = JTraductorPalette.TextSecondary,
    outline = JTraductorPalette.SurfaceCardBorder,
    error = JTraductorPalette.RecordingCoral,
    errorContainer = JTraductorPalette.RecordingContainer,
    onErrorContainer = Color(0xFF881337)
)

@Composable
fun JTraductorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightDashboardColors,
        content = content
    )
}
