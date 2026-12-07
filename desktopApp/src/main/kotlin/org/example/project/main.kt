package org.example.project

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.example.project.di.ensureKoinInitialized
import java.awt.Dimension

fun main() {
    ensureKoinInitialized()

    application {
        var isFloatingOverlay by remember { mutableStateOf(false) }

        val windowState = rememberWindowState(
            size = DpSize(1080.dp, 760.dp),
            position = WindowPosition.Aligned(Alignment.Center)
        )

        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            alwaysOnTop = isFloatingOverlay,
            title = if (isFloatingOverlay) {
                "JTraductor — Subtítulos en Vivo"
            } else {
                "JTraductor — Intérprete de Voz IA en Tiempo Real"
            }
        ) {
            window.minimumSize = if (isFloatingOverlay) Dimension(440, 290) else Dimension(420, 640)
            App(
                onDesktopFloatingModeChanged = { floating ->
                    if (isFloatingOverlay != floating) {
                        isFloatingOverlay = floating
                        windowState.size = if (floating) {
                            DpSize(680.dp, 360.dp)
                        } else {
                            DpSize(1080.dp, 760.dp)
                        }
                    }
                }
            )
        }
    }
}
