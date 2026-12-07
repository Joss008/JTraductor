package org.example.project.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.example.project.data.remote.GeminiApiException
import org.example.project.data.remote.InterpretationRemoteDataSource
import org.example.project.domain.audio.WavEncoder
import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.SpeakerSide
import org.example.project.domain.repository.ApiKeyRepository
import org.example.project.domain.repository.InterpreterRepository

class GeminiInterpreterRepository(
    private val remoteDataSource: InterpretationRemoteDataSource,
    private val apiKeyRepository: ApiKeyRepository
) : InterpreterRepository {

    companion object {
        const val MAX_CONTEXT_TURNS = 6
        private const val MIN_AUDIO_DURATION_MS = 280L
    }

    private val _conversationHistory = MutableStateFlow<List<ConversationTurn>>(emptyList())
    override val conversationHistory: StateFlow<List<ConversationTurn>> = _conversationHistory.asStateFlow()

    private var sequenceCounter = 0

    override suspend fun interpretAudio(
        wavBytes: ByteArray,
        speaker: SpeakerSide,
        sourceLanguage: LanguageOption,
        targetLanguage: LanguageOption,
        autoDetectBilingual: Boolean,
        maxContextTurns: Int
    ): Result<ConversationTurn> {
        return try {
            val durationMs = WavEncoder.estimateDurationMillis(wavBytes)
            if (durationMs < MIN_AUDIO_DURATION_MS) {
                return Result.failure(
                    GeminiApiException("Grabación muy corta (${durationMs}ms). Mantén presionado mientras hablas.")
                )
            }

            val apiKey = apiKeyRepository.effectiveApiKey.value
            val safeContextLimit = maxContextTurns.coerceIn(0, MAX_CONTEXT_TURNS)
            val recentContext = if (safeContextLimit == 0) {
                emptyList()
            } else {
                _conversationHistory.value.takeLast(safeContextLimit)
            }

            val interpretation = remoteDataSource.interpretAudio(
                apiKey = apiKey,
                wavBytes = wavBytes,
                sourceLanguage = sourceLanguage,
                targetLanguage = targetLanguage,
                recentTurns = recentContext,
                autoDetectBilingual = autoDetectBilingual
            )

            val transcription = interpretation.originalTranscription.trim()
            val translation = interpretation.translatedText.trim()

            if (transcription.isEmpty() || translation.isEmpty()) {
                return Result.failure(
                    GeminiApiException("No se detectó voz clara en el audio. Habla un poco más cerca del micrófono.")
                )
            }

            // En modo bilingüe automático, ajustamos origen/destino según el idioma realmente detectado
            val (resolvedSource, resolvedTarget, resolvedSpeaker) = if (autoDetectBilingual) {
                val detected = interpretation.detectedLanguage.lowercase()
                val spokeTarget = detected.contains(targetLanguage.displayName.lowercase()) ||
                    detected.contains(targetLanguage.nativeName.lowercase()) ||
                    detected == targetLanguage.code.lowercase()
                if (spokeTarget) {
                    Triple(targetLanguage, sourceLanguage, SpeakerSide.SPEAKER_B)
                } else {
                    Triple(sourceLanguage, targetLanguage, SpeakerSide.SPEAKER_A)
                }
            } else {
                Triple(sourceLanguage, targetLanguage, speaker)
            }

            val nextSeq = ++sequenceCounter
            val newTurn = ConversationTurn(
                id = "turn_${nextSeq}_${transcription.hashCode()}",
                speaker = resolvedSpeaker,
                sourceLanguage = resolvedSource,
                targetLanguage = resolvedTarget,
                detectedLanguage = interpretation.detectedLanguage.ifBlank { resolvedSource.displayName },
                originalTranscription = transcription,
                translatedText = translation,
                tone = interpretation.tone.ifBlank { "Neutral" },
                sequenceNumber = nextSeq
            )

            _conversationHistory.update { current -> current + newTurn }
            Result.success(newTurn)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun clearSession() {
        sequenceCounter = 0
        _conversationHistory.value = emptyList()
    }
}
