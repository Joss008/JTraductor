package org.example.project

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import org.example.project.di.ensureKoinInitialized
import org.example.project.presentation.theme.JTraductorTheme
import org.example.project.presentation.ui.InterpreterScreen

@Composable
@Preview
fun App(
    onDesktopFloatingModeChanged: (Boolean) -> Unit = {}
) {
    remember {
        ensureKoinInitialized()
        true
    }
    JTraductorTheme {
        InterpreterScreen(
            onDesktopFloatingModeChanged = onDesktopFloatingModeChanged
        )
    }
}
