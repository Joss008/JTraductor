package org.example.project

class JVMPlatform : Platform {
    override val name: String = "Desktop JVM (${System.getProperty("os.name")})"
    override val isAndroid: Boolean = false
    override val isDesktop: Boolean = true
}

actual fun getPlatform(): Platform = JVMPlatform()
