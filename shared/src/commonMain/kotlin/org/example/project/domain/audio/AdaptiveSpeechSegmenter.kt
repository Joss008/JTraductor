package org.example.project.domain.audio

/**
 * Estrategia polimórfica de segmentación de audio en tiempo real.
 * Cada modo (Cara a Cara vs Reunión/Llamada) define sus tiempos de corte y solapamiento.
 */
interface SegmentationPolicy {
    val pollIntervalMs: Long
    val naturalMinSegmentMs: Long
    val naturalPauseMs: Long
    val wordGapMinSegmentMs: Long
    val wordGapPauseMs: Long
    val wordGapOverlapMs: Int
    val maxSegmentMs: Long
    val maxWindowOverlapMs: Int
    val idlePrerollResetMs: Long
    val idlePrerollOverlapMs: Int
}

object FaceToFaceSegmentationPolicy : SegmentationPolicy {
    override val pollIntervalMs: Long = 50L
    override val naturalMinSegmentMs: Long = 700L
    override val naturalPauseMs: Long = 450L
    override val wordGapMinSegmentMs: Long = 2_000L
    override val wordGapPauseMs: Long = 150L
    override val wordGapOverlapMs: Int = 140
    override val maxSegmentMs: Long = 3_400L
    override val maxWindowOverlapMs: Int = 300
    override val idlePrerollResetMs: Long = 3_500L
    override val idlePrerollOverlapMs: Int = 240
}

object MeetingSegmentationPolicy : SegmentationPolicy {
    override val pollIntervalMs: Long = 50L
    override val naturalMinSegmentMs: Long = 700L
    override val naturalPauseMs: Long = 260L
    override val wordGapMinSegmentMs: Long = 1_600L
    override val wordGapPauseMs: Long = 110L
    override val wordGapOverlapMs: Int = 140
    override val maxSegmentMs: Long = 2_400L
    override val maxWindowOverlapMs: Int = 280
    override val idlePrerollResetMs: Long = 3_200L
    override val idlePrerollOverlapMs: Int = 180
}

sealed interface SegmenterDecision {
    data object Continue : SegmenterDecision
    data class FlushSegment(val overlapTailMs: Int, val isNaturalPause: Boolean) : SegmenterDecision
    data class ResetIdlePreroll(val overlapTailMs: Int) : SegmenterDecision
}

/**
 * Segmentador adaptativo con estimación continua del piso de ruido ambiental (noise floor)
 * e histéresis para detectar pausas de voz incluso en ambientes ruidosos.
 */
class AdaptiveSpeechSegmenter(
    private val policy: SegmentationPolicy
) {
    private var noiseFloor: Float = 0.010f
    private var calibrationSamples: Int = 0
    private var isSpeakingState: Boolean = false

    var segmentElapsedMs: Long = 0L
        private set
    var silenceRunMs: Long = 0L
        private set
    var hasVoiceInSegment: Boolean = false
        private set

    val silenceProgress: Float
        get() = if (!hasVoiceInSegment || segmentElapsedMs < policy.naturalMinSegmentMs) {
            0f
        } else {
            (silenceRunMs.toFloat() / policy.naturalPauseMs.toFloat()).coerceIn(0f, 1f)
        }

    fun currentNoiseFloor(): Float = noiseFloor

    fun resetSegmentTimers(initialElapsedMs: Long = 0L, keepVoiceFlag: Boolean = false) {
        segmentElapsedMs = initialElapsedMs
        silenceRunMs = 0L
        hasVoiceInSegment = keepVoiceFlag
        if (!keepVoiceFlag) {
            isSpeakingState = false
        }
    }

    fun step(amplitude: Float, suppressDetection: Boolean = false): SegmenterDecision {
        val dt = policy.pollIntervalMs
        if (suppressDetection) {
            // Mientras el altavoz reproduce TTS, no acumulamos silencio falso ni voz propia
            return SegmenterDecision.Continue
        }

        segmentElapsedMs += dt

        // Calibración inicial segura: solo tomar muestras bajas/estacionarias para que una voz sonando al inicio no bloquee la detección
        if (calibrationSamples < 6) {
            calibrationSamples++
            val clampedSample = amplitude.coerceIn(0.003f, 0.032f)
            noiseFloor = if (calibrationSamples == 1) {
                clampedSample
            } else {
                minOf(noiseFloor, clampedSample) * 0.6f + clampedSample * 0.4f
            }
        }

        val startThreshold = (noiseFloor * 2.15f + 0.007f).coerceIn(0.012f, 0.09f)
        val holdThreshold = (noiseFloor * 1.55f + 0.004f).coerceIn(0.008f, 0.07f)

        val activeThreshold = if (isSpeakingState) holdThreshold else startThreshold
        val isVoiceNow = amplitude >= activeThreshold

        if (isVoiceNow) {
            isSpeakingState = true
            hasVoiceInSegment = true
            silenceRunMs = 0L
        } else {
            isSpeakingState = false
            silenceRunMs += dt
            // Solo actualizamos el piso de ruido cuando no hay voz activa
            val alpha = if (amplitude < noiseFloor) 0.14f else 0.04f
            noiseFloor = (noiseFloor * (1f - alpha) + amplitude * alpha).coerceIn(0.004f, 0.08f)
        }

        val shouldFlushNaturalPause = hasVoiceInSegment &&
            segmentElapsedMs >= policy.naturalMinSegmentMs &&
            silenceRunMs >= policy.naturalPauseMs

        val shouldFlushWordGap = hasVoiceInSegment &&
            segmentElapsedMs >= policy.wordGapMinSegmentMs &&
            silenceRunMs >= policy.wordGapPauseMs

        val shouldFlushMaxWindow = hasVoiceInSegment &&
            segmentElapsedMs >= policy.maxSegmentMs

        return when {
            shouldFlushNaturalPause -> {
                resetSegmentTimers(initialElapsedMs = 0L, keepVoiceFlag = false)
                SegmenterDecision.FlushSegment(overlapTailMs = 0, isNaturalPause = true)
            }
            shouldFlushWordGap -> {
                resetSegmentTimers(
                    initialElapsedMs = policy.wordGapOverlapMs.toLong(),
                    keepVoiceFlag = isVoiceNow
                )
                SegmenterDecision.FlushSegment(
                    overlapTailMs = policy.wordGapOverlapMs,
                    isNaturalPause = false
                )
            }
            shouldFlushMaxWindow -> {
                resetSegmentTimers(
                    initialElapsedMs = policy.maxWindowOverlapMs.toLong(),
                    keepVoiceFlag = isVoiceNow
                )
                SegmenterDecision.FlushSegment(
                    overlapTailMs = policy.maxWindowOverlapMs,
                    isNaturalPause = false
                )
            }
            !hasVoiceInSegment && segmentElapsedMs >= policy.idlePrerollResetMs -> {
                resetSegmentTimers(
                    initialElapsedMs = policy.idlePrerollOverlapMs.toLong(),
                    keepVoiceFlag = false
                )
                SegmenterDecision.ResetIdlePreroll(overlapTailMs = policy.idlePrerollOverlapMs)
            }
            else -> SegmenterDecision.Continue
        }
    }
}
