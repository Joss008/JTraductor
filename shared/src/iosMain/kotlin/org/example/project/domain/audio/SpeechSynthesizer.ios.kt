package org.example.project.domain.audio

actual class SpeechSynthesizer actual constructor() {
    actual suspend fun speak(text: String, languageTag: String) = Unit

    actual fun stop() = Unit

    actual fun release() = Unit
}
