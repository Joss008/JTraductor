package org.example.project.domain.audio

import kotlin.math.min
import kotlin.math.sqrt

object WavEncoder {
    const val SAMPLE_RATE_HZ: Int = 16_000
    const val CHANNELS_MONO: Int = 1
    const val BITS_PER_SAMPLE_16: Int = 16
    const val WAV_HEADER_SIZE: Int = 44

    /**
     * Envuelve datos crudos PCM 16-bit signed little-endian mono a 16kHz
     * con una cabecera RIFF/WAVE estándar de 44 bytes.
     */
    fun encodePcm16Mono16kHz(
        pcmData: ByteArray,
        sampleRate: Int = SAMPLE_RATE_HZ,
        channels: Int = CHANNELS_MONO,
        bitsPerSample: Int = BITS_PER_SAMPLE_16
    ): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val dataSize = pcmData.size
        val chunkSize = 36 + dataSize

        val wav = ByteArray(WAV_HEADER_SIZE + dataSize)

        // ChunkID "RIFF"
        wav[0] = 'R'.code.toByte()
        wav[1] = 'I'.code.toByte()
        wav[2] = 'F'.code.toByte()
        wav[3] = 'F'.code.toByte()

        // ChunkSize (36 + SubChunk2Size)
        writeIntLE(wav, 4, chunkSize)

        // Format "WAVE"
        wav[8] = 'W'.code.toByte()
        wav[9] = 'A'.code.toByte()
        wav[10] = 'V'.code.toByte()
        wav[11] = 'E'.code.toByte()

        // Subchunk1ID "fmt "
        wav[12] = 'f'.code.toByte()
        wav[13] = 'm'.code.toByte()
        wav[14] = 't'.code.toByte()
        wav[15] = ' '.code.toByte()

        // Subchunk1Size (16 para PCM)
        writeIntLE(wav, 16, 16)

        // AudioFormat (1 = PCM lineal)
        writeShortLE(wav, 20, 1)

        // NumChannels (1 = Mono)
        writeShortLE(wav, 22, channels)

        // SampleRate (16000 Hz)
        writeIntLE(wav, 24, sampleRate)

        // ByteRate (SampleRate * NumChannels * BitsPerSample/8)
        writeIntLE(wav, 28, byteRate)

        // BlockAlign (NumChannels * BitsPerSample/8)
        writeShortLE(wav, 32, blockAlign)

        // BitsPerSample (16)
        writeShortLE(wav, 34, bitsPerSample)

        // Subchunk2ID "data"
        wav[36] = 'd'.code.toByte()
        wav[37] = 'a'.code.toByte()
        wav[38] = 't'.code.toByte()
        wav[39] = 'a'.code.toByte()

        // Subchunk2Size (NumSamples * NumChannels * BitsPerSample/8)
        writeIntLE(wav, 40, dataSize)

        // Datos PCM
        if (dataSize > 0) {
            pcmData.copyInto(destination = wav, destinationOffset = WAV_HEADER_SIZE)
        }

        return wav
    }

    /**
     * Calcula la duración estimada en milisegundos de un arreglo WAV de 16kHz, mono, 16-bit.
     */
    fun estimateDurationMillis(wavBytes: ByteArray): Long {
        val pcmSize = (wavBytes.size - WAV_HEADER_SIZE).coerceAtLeast(0)
        val bytesPerSecond = SAMPLE_RATE_HZ * CHANNELS_MONO * (BITS_PER_SAMPLE_16 / 8)
        return (pcmSize.toLong() * 1_000L) / bytesPerSecond
    }

    /**
     * Calcula la amplitud RMS normalizada (0f..1f) de un bloque PCM 16-bit little-endian.
     */
    fun calculateNormalizedAmplitude(buffer: ByteArray, bytesRead: Int): Float {
        if (bytesRead < 2) return 0f
        val limit = min(bytesRead, buffer.size) - 1
        var sumSquares = 0.0
        var sampleCount = 0
        var i = 0
        while (i < limit) {
            val low = buffer[i].toInt() and 0xFF
            val high = buffer[i + 1].toInt() // con signo
            val sample = (high shl 8) or low
            sumSquares += sample.toDouble() * sample.toDouble()
            sampleCount++
            i += 2
        }
        if (sampleCount == 0) return 0f
        val rms = sqrt(sumSquares / sampleCount) / 32768.0
        // Escala perceptual de alta sensibilidad para micrófonos de portátil y escritorio
        return (rms * 7.5).toFloat().coerceIn(0f, 1f)
    }

    private fun writeIntLE(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value and 0xFF).toByte()
        target[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        target[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        target[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value and 0xFF).toByte()
        target[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}
