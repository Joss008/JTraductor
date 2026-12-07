package org.example.project.domain.audio

expect class SpeechSynthesizer() {
    suspend fun speak(text: String, languageTag: String)

    fun stop()

    fun release()
}
