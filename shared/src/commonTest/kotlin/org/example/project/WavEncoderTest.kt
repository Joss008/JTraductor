package org.example.project

import org.example.project.domain.audio.WavEncoder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WavEncoderTest {
    @Test
    fun encodesValidRiffWaveHeaderFor16kHzMono16Bit() {
        val pcmSamples = ByteArray(32_000) // 1 segundo exacto (16000 muestras * 2 bytes)
        val wav = WavEncoder.encodePcm16Mono16kHz(pcmSamples)

        assertEquals(44 + 32_000, wav.size)
        assertEquals("RIFF", wav.sliceArray(0..3).decodeToString())
        assertEquals("WAVE", wav.sliceArray(8..11).decodeToString())
        assertEquals("fmt ", wav.sliceArray(12..15).decodeToString())
        assertEquals("data", wav.sliceArray(36..39).decodeToString())
        assertEquals(1_000L, WavEncoder.estimateDurationMillis(wav))
    }

    @Test
    fun calculatesZeroAmplitudeForSilenceAndHighAmplitudeForVoiceSignal() {
        val silence = ByteArray(1600)
        assertEquals(0f, WavEncoder.calculateNormalizedAmplitude(silence, silence.size))

        // Onda senoidal de 440Hz al ~50% de amplitud en PCM 16-bit little-endian
        val toneBytes = ByteArray(1600)
        var i = 0
        var sampleIndex = 0
        while (i < toneBytes.size - 1) {
            val sample = (sin(2.0 * PI * 440.0 * sampleIndex / 16_000.0) * 16_000.0).toInt()
            toneBytes[i] = (sample and 0xFF).toByte()
            toneBytes[i + 1] = ((sample ushr 8) and 0xFF).toByte()
            i += 2
            sampleIndex++
        }

        val amp = WavEncoder.calculateNormalizedAmplitude(toneBytes, toneBytes.size)
        assertTrue(amp > 0.065f, "La señal audible debe superar el umbral VAD (amp=$amp)")
    }
}
