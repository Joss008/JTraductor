package org.example.project.domain.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.example.project.platform.AndroidPlatformBridge
import java.io.ByteArrayOutputStream

actual class AudioRecorder actual constructor() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _amplitude = MutableStateFlow(0f)
    actual val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val pcmLock = Any()
    private val pcmStream = ByteArrayOutputStream()

    @Volatile
    private var isRecording = false
    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null

    actual fun hasPermission(): Boolean = AndroidPlatformBridge.hasRecordAudioPermission()

    actual suspend fun ensurePermission(): Boolean = AndroidPlatformBridge.requestRecordAudioPermission()

    @SuppressLint("MissingPermission")
    actual suspend fun startRecording(captureSystemAudio: Boolean) = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            throw SecurityException("Permiso RECORD_AUDIO no concedido.")
        }
        if (isRecording) {
            stopRecording()
        }

        val minBufferSize = AudioRecord.getMinBufferSize(
            WavEncoder.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBufferSize <= 0) {
            throw IllegalStateException("El micrófono no soporta captura PCM 16kHz 16-bit mono.")
        }

        val bufferSize = maxOf(minBufferSize * 2, 6400)
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            WavEncoder.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException("No se pudo inicializar el micrófono en este dispositivo Android.")
        }

        synchronized(pcmLock) {
            pcmStream.reset()
        }

        audioRecord = record
        isRecording = true
        record.startRecording()

        recordingJob = scope.launch {
            val readBuffer = ByteArray(1600) // ~50ms a 16kHz 16-bit mono
            while (isActive && isRecording) {
                val read = record.read(readBuffer, 0, readBuffer.size)
                if (read > 0) {
                    synchronized(pcmLock) {
                        pcmStream.write(readBuffer, 0, read)
                    }
                    _amplitude.value = WavEncoder.calculateNormalizedAmplitude(readBuffer, read)
                } else if (read < 0) {
                    break
                }
            }
        }
    }

    actual suspend fun drainRecordedWavSegment(overlapTailMs: Int): ByteArray = withContext(Dispatchers.IO) {
        val pcmBytes = synchronized(pcmLock) {
            val bytes = pcmStream.toByteArray()
            pcmStream.reset()
            if (overlapTailMs > 0 && bytes.isNotEmpty()) {
                val tailBytes = ((WavEncoder.SAMPLE_RATE_HZ * overlapTailMs) / 1000) * 2
                val safeTail = (tailBytes and -2).coerceAtMost(bytes.size)
                if (safeTail > 0) {
                    pcmStream.write(bytes, bytes.size - safeTail, safeTail)
                }
            }
            bytes
        }
        WavEncoder.encodePcm16Mono16kHz(pcmBytes)
    }

    actual suspend fun stopRecording(): ByteArray = withContext(Dispatchers.IO) {
        isRecording = false
        val record = audioRecord
        audioRecord = null

        runCatching {
            if (record?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                record.stop()
            }
        }
        recordingJob?.join()
        recordingJob = null
        runCatching { record?.release() }

        _amplitude.value = 0f

        val pcmBytes = synchronized(pcmLock) {
            val bytes = pcmStream.toByteArray()
            pcmStream.reset()
            bytes
        }
        WavEncoder.encodePcm16Mono16kHz(pcmBytes)
    }

    actual fun release() {
        isRecording = false
        val record = audioRecord
        audioRecord = null
        runCatching { record?.stop() }
        runCatching { record?.release() }
        _amplitude.value = 0f
        scope.cancel()
    }
}
