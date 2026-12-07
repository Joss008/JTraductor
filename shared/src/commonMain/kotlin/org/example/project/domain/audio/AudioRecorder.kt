package org.example.project.domain.audio

import kotlinx.coroutines.flow.StateFlow

expect class AudioRecorder() {
    val amplitude: StateFlow<Float>

    fun hasPermission(): Boolean

    suspend fun ensurePermission(): Boolean

    suspend fun startRecording(captureSystemAudio: Boolean = false)

    suspend fun drainRecordedWavSegment(overlapTailMs: Int = 0): ByteArray

    suspend fun stopRecording(): ByteArray

    fun release()
}
