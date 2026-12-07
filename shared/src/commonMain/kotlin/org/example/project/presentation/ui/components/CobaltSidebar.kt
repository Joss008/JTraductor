package org.example.project.presentation.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.example.project.presentation.theme.JTraductorPalette

enum class DashboardSection(val label: String) {
    INTERPRETER("Traducir"),
    FACE_TO_FACE("Cara a Cara"),
    MEETING_LIVE("Reunión"),
    HISTORY("Historial"),
    SETTINGS("Ajustes")
}

private data class SidebarNavItem(
    val section: DashboardSection,
    val icon: ImageVector,
    val badgeCount: Int? = null
)

@Composable
fun CobaltSidebar(
    selectedSection: DashboardSection,
    historyCount: Int,
    hasConfiguredApiKey: Boolean,
    isUsingCustomEndpoint: Boolean,
    isExpanded: Boolean,
    onSelectSection: (DashboardSection) -> Unit,
    onOpenSettingsDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Solo los 4 módulos reales; Ajustes/Conexión vive limpio en el pie del sidebar sin repetirse
    val navItems = listOf(
        SidebarNavItem(DashboardSection.INTERPRETER, AppIcons.Mic),
        SidebarNavItem(DashboardSection.FACE_TO_FACE, AppIcons.FlipMirror),
        SidebarNavItem(DashboardSection.MEETING_LIVE, AppIcons.VolumeUp),
        SidebarNavItem(
            DashboardSection.HISTORY,
            AppIcons.History,
            badgeCount = historyCount.takeIf { it > 0 }
        )
    )

    val sidebarBrush = Brush.verticalGradient(
        colors = listOf(
            JTraductorPalette.CobaltTop,
            JTraductorPalette.CobaltMid,
            JTraductorPalette.CobaltBottom
        )
    )

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(if (isExpanded) 224.dp else 74.dp),
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .background(sidebarBrush)
                .padding(
                    horizontal = if (isExpanded) 14.dp else 10.dp,
                    vertical = 18.dp
                ),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = if (isExpanded) Alignment.Start else Alignment.CenterHorizontally
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = if (isExpanded) Alignment.Start else Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = if (isExpanded) 6.dp else 0.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Mic,
                                contentDescription = "JTraductor",
                                tint = JTraductorPalette.CobaltTop,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    if (isExpanded) {
                        Column {
                            Text(
                                text = "JTraductor",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = "Intérprete de Voz IA",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f),
                                maxLines = 1
                            )
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = if (isExpanded) Alignment.Start else Alignment.CenterHorizontally
                ) {
                    navItems.forEach { item ->
                        val isSelected = selectedSection == item.section
                        if (isExpanded) {
                            ExpandedSidebarPill(
                                label = item.section.label,
                                icon = item.icon,
                                badgeCount = item.badgeCount,
                                isSelected = isSelected,
                                onClick = { onSelectSection(item.section) }
                            )
                        } else {
                            CompactSidebarIcon(
                                label = item.section.label,
                                icon = item.icon,
                                isSelected = isSelected,
                                onClick = { onSelectSection(item.section) }
                            )
                        }
                    }
                }
            }

            // Pie del Sidebar: único acceso limpio a Ajustes y estado de conexión
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = if (isExpanded) Alignment.Start else Alignment.CenterHorizontally
            ) {
                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                if (isExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenSettingsDialog)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.Settings,
                                contentDescription = "Ajustes",
                                tint = if (hasConfiguredApiKey) Color.White else Color(0xFFFDE68A),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isUsingCustomEndpoint -> "Endpoint Seguro"
                                    hasConfiguredApiKey -> "Gemini Activo"
                                    else -> "Sin conexión"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = if (hasConfiguredApiKey) "Ajustes de conexión" else "Toca para configurar",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasConfiguredApiKey) {
                                    Color.White.copy(alpha = 0.72f)
                                } else {
                                    Color(0xFFFDE68A)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onOpenSettingsDialog),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Settings,
                            contentDescription = "Ajustes",
                            tint = if (hasConfiguredApiKey) Color.White else Color(0xFFFDE68A),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedSidebarPill(
    label: String,
    icon: ImageVector,
    badgeCount: Int?,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (isSelected) Color.White else Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isSelected) JTraductorPalette.CobaltTop else Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) JTraductorPalette.CobaltBottom else Color.White.copy(alpha = 0.9f),
                    maxLines = 1
                )
            }

            if (badgeCount != null) {
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) JTraductorPalette.CobaltTop else Color.White.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactSidebarIcon(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (isSelected) Color.White else Color.Transparent
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isSelected) JTraductorPalette.CobaltTop else Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Barra inferior móvil moderna y clara:
 * superficie blanca elevada con 4 destinos y etiquetas siempre visibles.
 */
@Composable
fun MobileBottomNavBar(
    selectedSection: DashboardSection,
    historyCount: Int = 0,
    onSelectSection: (DashboardSection) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        SidebarNavItem(DashboardSection.INTERPRETER, AppIcons.Mic),
        SidebarNavItem(DashboardSection.FACE_TO_FACE, AppIcons.FlipMirror),
        SidebarNavItem(DashboardSection.MEETING_LIVE, AppIcons.VolumeUp),
        SidebarNavItem(
            DashboardSection.HISTORY,
            AppIcons.History,
            badgeCount = historyCount.takeIf { it > 0 }
        )
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = JTraductorPalette.SurfaceDark,
        border = BorderStroke(1.dp, JTraductorPalette.SurfaceCardBorder),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = selectedSection == item.section
                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) JTraductorPalette.SpeakerAContainer else Color.Transparent,
                    animationSpec = tween(180)
                )
                val itemColor by animateColorAsState(
                    targetValue = if (isSelected) JTraductorPalette.CobaltTop else JTraductorPalette.TextSecondary,
                    animationSpec = tween(180)
                )

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelectSection(item.section) },
                    shape = RoundedCornerShape(18.dp),
                    color = pillBg
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.section.label,
                                tint = itemColor,
                                modifier = Modifier.size(20.dp)
                            )
                            if (item.badgeCount != null) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(JTraductorPalette.CobaltTop, CircleShape)
                                )
                            }
                        }
                        Text(
                            text = item.section.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = itemColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
