package org.example.project.domain.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.Mixer
import javax.sound.sampled.TargetDataLine

actual class AudioRecorder actual constructor() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _amplitude = MutableStateFlow(0f)
    actual val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val candidateSampleRates = listOf(16_000, 44_100, 48_000)

    private val pcmLock = Any()
    private val pcmStream = ByteArrayOutputStream()

    @Volatile
    private var isRecording = false
    private var targetLine: TargetDataLine? = null
    private var loopbackProcess: Process? = null
    private var recordingJob: Job? = null

    private fun openBestCompatibleLine(): Pair<TargetDataLine, Int>? {
        for (rate in candidateSampleRates) {
            val format = AudioFormat(
                rate.toFloat(),
                WavEncoder.BITS_PER_SAMPLE_16,
                WavEncoder.CHANNELS_MONO,
                true,
                false
            )
            val lineInfo = DataLine.Info(TargetDataLine::class.java, format)
            if (AudioSystem.isLineSupported(lineInfo)) {
                val defaultOpened = runCatching {
                    (AudioSystem.getLine(lineInfo) as TargetDataLine).apply {
                        val bufBytes = (rate / 4) * 2
                        open(format, maxOf(bufBytes, 8192))
                        start()
                    }
                }.getOrNull()
                if (defaultOpened != null) {
                    println("[JTraductor Audio] Micrófono predeterminado del sistema abierto @ ${rate}Hz")
                    return defaultOpened to rate
                }
            }
        }

        val mixers: List<Mixer.Info> = AudioSystem.getMixerInfo().filter { info ->
            val n = "${info.name} ${info.description}".lowercase()
            !n.contains("stereo mix") && !n.contains("mezcla")
        }

        for (mixerInfo in mixers) {
            for (rate in candidateSampleRates) {
                val format = AudioFormat(
                    rate.toFloat(),
                    WavEncoder.BITS_PER_SAMPLE_16,
                    WavEncoder.CHANNELS_MONO,
                    true,
                    false
                )
                val lineInfo = DataLine.Info(TargetDataLine::class.java, format)
                val opened = runCatching {
                    val mixer = AudioSystem.getMixer(mixerInfo)
                    if (!mixer.isLineSupported(lineInfo)) return@runCatching null
                    (mixer.getLine(lineInfo) as TargetDataLine).apply {
                        val bufBytes = (rate / 4) * 2
                        open(format, maxOf(bufBytes, 8192))
                        start()
                    }
                }.getOrNull()

                if (opened != null) {
                    println("[JTraductor Audio] Micrófono alternativo abierto: ${mixerInfo.name} @ ${rate}Hz")
                    return opened to rate
                }
            }
        }
        return null
    }

    actual fun hasPermission(): Boolean {
        val osName = System.getProperty("os.name").orEmpty().lowercase()
        if (osName.contains("win")) return true
        return candidateSampleRates.any { rate ->
            val fmt = AudioFormat(rate.toFloat(), 16, 1, true, false)
            AudioSystem.isLineSupported(DataLine.Info(TargetDataLine::class.java, fmt))
        }
    }

    actual suspend fun ensurePermission(): Boolean = hasPermission()

    actual suspend fun startRecording(captureSystemAudio: Boolean) = withContext(Dispatchers.IO) {
        if (isRecording) {
            stopRecording()
        }

        synchronized(pcmLock) {
            pcmStream.reset()
        }

        if (captureSystemAudio) {
            val proc = WasapiLoopbackHelper.startLoopbackProcess()
            if (proc != null) {
                println("[JTraductor Audio] Capturando audio de salida del PC (WASAPI Loopback 16kHz)")
                loopbackProcess = proc
                isRecording = true
                startLoopbackStreamReader(proc)
                return@withContext
            }
            println("[JTraductor Audio] WASAPI Loopback no disponible, usando micrófono como respaldo.")
        }

        val (line, captureSampleRate) = openBestCompatibleLine()
            ?: throw IllegalStateException("No se detectó un dispositivo de audio disponible en este equipo.")

        targetLine = line
        isRecording = true

        recordingJob = scope.launch {
            val maxChunkBytes = ((captureSampleRate / 10) * 2).coerceAtLeast(3200)
            val readBuffer = ByteArray(maxChunkBytes)

            while (isActive && isRecording) {
                val available = try {
                    line.available()
                } catch (_: Exception) {
                    -1
                }

                if (available < 0) break
                val bytesToRead = minOf(available, readBuffer.size) and -2
                if (bytesToRead <= 0) {
                    delay(15L)
                    continue
                }

                val read = try {
                    line.read(readBuffer, 0, bytesToRead)
                } catch (_: Exception) {
                    -1
                }

                if (read > 0) {
                    val normalized16k = if (captureSampleRate == WavEncoder.SAMPLE_RATE_HZ) {
                        readBuffer.copyOf(read)
                    } else {
                        downsamplePcm16MonoTo16kHz(readBuffer, read, captureSampleRate)
                    }
                    synchronized(pcmLock) {
                        pcmStream.write(normalized16k, 0, normalized16k.size)
                    }
                    _amplitude.value = WavEncoder.calculateNormalizedAmplitude(
                        normalized16k,
                        normalized16k.size
                    )
                } else if (read < 0) {
                    break
                }
            }
        }
    }

    private fun startLoopbackStreamReader(proc: Process) {
        recordingJob = scope.launch {
            val input = proc.inputStream
            val readBuffer = ByteArray(3200)
            var carryByte: Int = -1

            while (isActive && isRecording && proc.isAlive) {
                val avail = try {
                    input.available()
                } catch (_: Exception) {
                    -1
                }
                if (avail < 0) break
                if (avail == 0) {
                    delay(15L)
                    continue
                }

                val toRead = minOf(avail, readBuffer.size - 1)
                val offset = if (carryByte >= 0) {
                    readBuffer[0] = carryByte.toByte()
                    carryByte = -1
                    1
                } else {
                    0
                }

                val read = try {
                    input.read(readBuffer, offset, toRead)
                } catch (_: Exception) {
                    -1
                }
                if (read < 0) break

                val totalBytes = offset + read
                val alignedBytes = totalBytes and -2
                if (totalBytes > alignedBytes) {
                    carryByte = readBuffer[alignedBytes].toInt() and 0xFF
                }

                if (alignedBytes > 0) {
                    synchronized(pcmLock) {
                        pcmStream.write(readBuffer, 0, alignedBytes)
                    }
                    _amplitude.value = WavEncoder.calculateNormalizedAmplitude(readBuffer, alignedBytes)
                }
            }
        }
    }

    private fun downsamplePcm16MonoTo16kHz(
        input: ByteArray,
        bytesRead: Int,
        inputSampleRate: Int
    ): ByteArray {
        val inputSamples = bytesRead / 2
        if (inputSamples <= 0) return ByteArray(0)
        val ratio = inputSampleRate.toDouble() / WavEncoder.SAMPLE_RATE_HZ.toDouble()
        val outputSamples = (inputSamples / ratio).toInt().coerceAtLeast(1)
        val out = ByteArray(outputSamples * 2)

        for (outIdx in 0 until outputSamples) {
            val srcPos = outIdx * ratio
            val idx0 = srcPos.toInt().coerceIn(0, inputSamples - 1)
            val idx1 = (idx0 + 1).coerceIn(0, inputSamples - 1)
            val frac = srcPos - idx0

            val s0 = ((input[idx0 * 2 + 1].toInt() shl 8) or (input[idx0 * 2].toInt() and 0xFF))
            val s1 = ((input[idx1 * 2 + 1].toInt() shl 8) or (input[idx1 * 2].toInt() and 0xFF))
            val interpolated = (s0 + (s1 - s0) * frac).toInt().coerceIn(-32768, 32767)

            out[outIdx * 2] = (interpolated and 0xFF).toByte()
            out[outIdx * 2 + 1] = ((interpolated ushr 8) and 0xFF).toByte()
        }
        return out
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

        val proc = loopbackProcess
        loopbackProcess = null
        if (proc != null) {
            runCatching { proc.destroyForcibly() }
        }

        withTimeoutOrNull(400L) {
            recordingJob?.join()
        }
        recordingJob?.cancel()
        recordingJob = null

        val line = targetLine
        targetLine = null
        _amplitude.value = 0f

        if (line != null) {
            scope.launch {
                runCatching { line.stop() }
                runCatching { line.close() }
            }
        }

        val pcmBytes = synchronized(pcmLock) {
            val bytes = pcmStream.toByteArray()
            pcmStream.reset()
            bytes
        }
        WavEncoder.encodePcm16Mono16kHz(pcmBytes)
    }

    actual fun release() {
        isRecording = false
        recordingJob?.cancel()
        recordingJob = null

        val proc = loopbackProcess
        loopbackProcess = null
        if (proc != null) {
            runCatching { proc.destroyForcibly() }
        }

        val line = targetLine
        targetLine = null
        _amplitude.value = 0f
        if (line != null) {
            Thread {
                runCatching { line.stop() }
                runCatching { line.close() }
            }.apply { isDaemon = true }.start()
        }
        scope.cancel()
    }
}
