package org.example.project

interface Platform {
    val name: String
    val isAndroid: Boolean
    val isDesktop: Boolean
    val isAndroidEmulator: Boolean
        get() = false
}

expect fun getPlatform(): Platform
