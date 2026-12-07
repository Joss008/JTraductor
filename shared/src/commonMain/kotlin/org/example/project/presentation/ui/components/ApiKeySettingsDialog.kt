package org.example.project.presentation.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import org.example.project.presentation.theme.JTraductorPalette

@Composable
fun ApiKeySettingsDialog(
    initialUserKey: String,
    initialEndpointUrl: String,
    initialAppToken: String,
    hasBuildConfigDefault: Boolean,
    hasBuildConfigEndpoint: Boolean,
    isAutoSpeakEnabled: Boolean,
    onToggleAutoSpeak: () -> Unit,
    onSaveEndpointConfig: (endpointUrl: String, appToken: String) -> Unit,
    onClearEndpointConfig: () -> Unit,
    onSaveKey: (String) -> Unit,
    onClearUserKey: () -> Unit,
    onDismiss: () -> Unit
) {
    val isPreconfigured = hasBuildConfigDefault || hasBuildConfigEndpoint
    val hasManualOverride = initialUserKey.isNotBlank() || initialEndpointUrl.isNotBlank()
    var showAdvancedConnection by remember(isPreconfigured, hasManualOverride) {
        mutableStateOf(!isPreconfigured || hasManualOverride)
    }

    var useEndpointTab by remember(initialEndpointUrl, hasBuildConfigEndpoint) {
        mutableStateOf(initialEndpointUrl.isNotBlank() || (hasBuildConfigEndpoint && initialUserKey.isBlank()))
    }
    var endpointInput by remember(initialEndpointUrl) { mutableStateOf(initialEndpointUrl) }
    var tokenInput by remember(initialAppToken) { mutableStateOf(initialAppToken) }
    var apiKeyInput by remember(initialUserKey) { mutableStateOf(initialUserKey) }
    var isSecretVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(26.dp),
        containerColor = JTraductorPalette.SurfaceDark,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Ajustes de JTraductor",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = JTraductorPalette.TextPrimary
                )
                Text(
                    text = if (isPreconfigured && !showAdvancedConnection) {
                        "Preferencias de voz y estado del servicio"
                    } else {
                        "Configura tu conexión con Gemini o Backend"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = JTraductorPalette.TextSecondary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = JTraductorPalette.SurfaceElevated
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Lectura automática por voz",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = JTraductorPalette.TextPrimary
                            )
                            Text(
                                text = "Reproducir traducción en voz alta",
                                style = MaterialTheme.typography.labelSmall,
                                color = JTraductorPalette.TextSecondary
                            )
                        }
                        Switch(
                            checked = isAutoSpeakEnabled,
                            onCheckedChange = { onToggleAutoSpeak() }
                        )
                    }
                }

                if (isPreconfigured && !showAdvancedConnection) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = JTraductorPalette.SpeakingContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Servicio conectado automáticamente",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = JTraductorPalette.SpeakingEmerald
                            )
                            Text(
                                text = "La aplicación ya está lista para traducir sin configuración adicional.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF065F46)
                            )
                        }
                    }

                    TextButton(
                        onClick = { showAdvancedConnection = true },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(
                            text = "Configuración avanzada",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                } else {
                    // Selector de modo de conexión: Endpoint + Token vs API Key directa
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ConnectionTabChip(
                            title = "Endpoint + Token",
                            selected = useEndpointTab,
                            onClick = { useEndpointTab = true },
                            modifier = Modifier.weight(1f)
                        )
                        ConnectionTabChip(
                            title = "Gemini API Key",
                            selected = !useEndpointTab,
                            onClick = { useEndpointTab = false },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (useEndpointTab) {
                        if (hasBuildConfigEndpoint) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = JTraductorPalette.SpeakingContainer
                            ) {
                                Text(
                                    text = "Endpoint predeterminado activo automáticamente.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = JTraductorPalette.SpeakingEmerald,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = endpointInput,
                            onValueChange = { endpointInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            label = { Text("URL del Endpoint") },
                            placeholder = { Text("https://tu-servidor.com") }
                        )

                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            label = { Text("Bearer Token (opcional)") },
                            placeholder = { Text("mi-token-secreto") },
                            visualTransformation = if (isSecretVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                TextButton(onClick = { isSecretVisible = !isSecretVisible }) {
                                    Text(
                                        text = if (isSecretVisible) "Ocultar" else "Mostrar",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        )

                        if (initialEndpointUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    endpointInput = ""
                                    tokenInput = ""
                                    onClearEndpointConfig()
                                }
                            ) {
                                Text("Volver a configuración automática")
                            }
                        }
                    } else {
                        if (hasBuildConfigDefault) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = JTraductorPalette.SpeakingContainer
                            ) {
                                Text(
                                    text = "Clave predeterminada activa automáticamente.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = JTraductorPalette.SpeakingEmerald,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            label = { Text("GEMINI_API_KEY") },
                            placeholder = { Text("AIzaSy...") },
                            visualTransformation = if (isSecretVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                TextButton(onClick = { isSecretVisible = !isSecretVisible }) {
                                    Text(
                                        text = if (isSecretVisible) "Ocultar" else "Mostrar",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        )

                        if (initialUserKey.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            OutlinedButton(
                                onClick = {
                                    apiKeyInput = ""
                                    onClearUserKey()
                                }
                            ) {
                                Text("Eliminar clave guardada")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (showAdvancedConnection) {
                Button(
                    onClick = {
                        if (useEndpointTab) {
                            onSaveEndpointConfig(endpointInput, tokenInput)
                        } else {
                            onSaveKey(apiKeyInput)
                        }
                    }
                ) {
                    Text("Guardar")
                }
            } else {
                Button(onClick = onDismiss) {
                    Text("Listo")
                }
            }
        },
        dismissButton = {
            if (showAdvancedConnection) {
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
            }
        }
    )
}

@Composable
private fun ConnectionTabChip(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) JTraductorPalette.CobaltTop else JTraductorPalette.SurfaceElevated,
        border = BorderStroke(
            1.dp,
            if (selected) JTraductorPalette.CobaltTop else JTraductorPalette.SurfaceCardBorder
        )
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else JTraductorPalette.TextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        )
    }
}
