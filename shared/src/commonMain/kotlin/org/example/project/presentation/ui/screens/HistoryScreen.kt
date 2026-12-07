package org.example.project.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.example.project.domain.model.ConversationTurn
import org.example.project.presentation.theme.JTraductorPalette
import org.example.project.presentation.ui.components.ConversationRowCard
import org.example.project.presentation.ui.components.FloatingSettingsGearButton

@Composable
fun HistoryScreen(
    turns: List<ConversationTurn>,
    activeSpeakingTurnId: String?,
    hasApiKey: Boolean,
    onReplayTurn: (ConversationTurn) -> Unit,
    onClearConversation: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Historial de la sesión",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = JTraductorPalette.TextPrimary
                )
                Text(
                    text = "${turns.size} ${if (turns.size == 1) "traducción registrada" else "traducciones registradas"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = JTraductorPalette.TextSecondary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (turns.isNotEmpty()) {
                    OutlinedButton(onClick = onClearConversation) {
                        Text("Limpiar sesión")
                    }
                }
                FloatingSettingsGearButton(
                    hasApiKey = hasApiKey,
                    onClick = onOpenSettings
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(24.dp),
            color = JTraductorPalette.SurfaceDark,
            border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder)
        ) {
            if (turns.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tu historial aparecerá aquí conforme traduzcas intervenciones.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JTraductorPalette.TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = turns.reversed(),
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
