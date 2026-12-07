package org.example.project.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

object AndroidPlatformBridge {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var permissionRequesterOwner: Any? = null

    @Volatile
    private var permissionRequester: (suspend () -> Boolean)? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun registerPermissionRequester(owner: Any, requester: suspend () -> Boolean) {
        permissionRequesterOwner = owner
        permissionRequester = requester
    }

    fun unregisterPermissionRequester(owner: Any) {
        if (permissionRequesterOwner === owner) {
            permissionRequesterOwner = null
            permissionRequester = null
        }
    }

    fun requireContext(): Context {
        return appContext
            ?: throw IllegalStateException("AndroidPlatformBridge no inicializado. Llama a AndroidPlatformBridge.init(context) en MainActivity.")
    }

    fun hasRecordAudioPermission(): Boolean {
        val ctx = appContext ?: return false
        return ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun requestRecordAudioPermission(): Boolean {
        if (hasRecordAudioPermission()) return true
        val requester = permissionRequester ?: return false
        return requester.invoke()
    }
}
