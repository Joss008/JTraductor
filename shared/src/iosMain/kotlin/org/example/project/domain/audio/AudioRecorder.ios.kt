package org.example.project.domain.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual class AudioRecorder actual constructor() {
    private val _amplitude = MutableStateFlow(0f)
    actual val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    actual fun hasPermission(): Boolean = false

    actual suspend fun ensurePermission(): Boolean = false

    actual suspend fun startRecording(captureSystemAudio: Boolean) {
        throw UnsupportedOperationException("Captura de audio no implementada en iOS para este target.")
    }

    actual suspend fun drainRecordedWavSegment(overlapTailMs: Int): ByteArray =
        WavEncoder.encodePcm16Mono16kHz(ByteArray(0))

    actual suspend fun stopRecording(): ByteArray = WavEncoder.encodePcm16Mono16kHz(ByteArray(0))

    actual fun release() = Unit
}
