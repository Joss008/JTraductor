package org.example.project

import android.Manifest
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import kotlinx.coroutines.CompletableDeferred
import org.example.project.di.ensureKoinInitialized
import org.example.project.platform.AndroidPlatformBridge

class MainActivity : ComponentActivity() {

    private var pendingPermissionDeferred: CompletableDeferred<Boolean>? = null

    private val recordAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        pendingPermissionDeferred?.complete(granted)
        pendingPermissionDeferred = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Iconos oscuros sobre el fondo claro (#F1F4F9) del Dashboard de JTraductor
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        AndroidPlatformBridge.init(applicationContext)
        AndroidPlatformBridge.registerPermissionRequester(owner = this) {
            if (AndroidPlatformBridge.hasRecordAudioPermission()) {
                true
            } else {
                val deferred = CompletableDeferred<Boolean>()
                pendingPermissionDeferred = deferred
                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                deferred.await()
            }
        }

        ensureKoinInitialized()

        setContent {
            App()
        }
    }

    override fun onDestroy() {
        AndroidPlatformBridge.unregisterPermissionRequester(owner = this)
        pendingPermissionDeferred?.complete(false)
        pendingPermissionDeferred = null
        super.onDestroy()
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
