package org.example.project

import org.example.project.domain.audio.AdaptiveSpeechSegmenter
import org.example.project.domain.audio.FaceToFaceSegmentationPolicy
import org.example.project.domain.audio.MeetingSegmentationPolicy
import org.example.project.domain.audio.SegmenterDecision
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AdaptiveSpeechSegmenterTest {

    @Test
    fun detectsSpeechPauseEvenWithElevatedBackgroundNoise() {
        val segmenter = AdaptiveSpeechSegmenter(FaceToFaceSegmentationPolicy)

        // 300ms de ruido ambiental constante (~0.035)
        repeat(6) {
            val d = segmenter.step(0.035f)
            assertEquals(SegmenterDecision.Continue, d)
        }

        // Persona habla claramente por encima del ruido (~0.16) durante 800ms
        repeat(16) {
            segmenter.step(0.16f)
        }
        assertTrue(segmenter.hasVoiceInSegment)

        // Persona deja de hablar y vuelve al ruido de fondo (~0.035): debe detectar pausa en <= 500ms
        var flushed = false
        repeat(12) {
            if (segmenter.step(0.035f) is SegmenterDecision.FlushSegment) {
                flushed = true
            }
        }
        assertTrue(flushed, "Debe detectar el silencio/pausa aunque haya ruido ambiental de fondo")
    }

    @Test
    fun meetingPolicyFragmentsContinuousSpeechWithOverlapTail() {
        val segmenter = AdaptiveSpeechSegmenter(MeetingSegmentationPolicy)

        var flushOverlap: Int? = null
        // Habla continua durante 3s
        repeat(65) {
            val decision = segmenter.step(0.18f)
            if (decision is SegmenterDecision.FlushSegment && flushOverlap == null) {
                flushOverlap = decision.overlapTailMs
            }
        }

        assertEquals(MeetingSegmentationPolicy.maxWindowOverlapMs, flushOverlap)
    }
}
