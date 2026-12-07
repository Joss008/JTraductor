package org.example.project.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import org.example.project.domain.audio.AdaptiveSpeechSegmenter
import org.example.project.domain.audio.AudioRecorder
import org.example.project.domain.audio.FaceToFaceSegmentationPolicy
import org.example.project.domain.audio.MeetingSegmentationPolicy
import org.example.project.domain.audio.SegmentationPolicy
import org.example.project.domain.audio.SegmenterDecision
import org.example.project.domain.audio.SpeechSynthesizer
import org.example.project.domain.model.ConversationTurn
import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.MicInteractionMode
import org.example.project.domain.model.SpeakerSide
import org.example.project.domain.repository.ApiKeyRepository
import org.example.project.domain.repository.InterpreterRepository

/**
 * Estrategia polimórfica que define cómo se captura, fragmenta, traduce y reproduce
 * cada flujo en tiempo real (Conversación Cara a Cara vs Modo Reunión / Llamada).
 */
private interface RealtimePipelineStrategy {
    val policy: SegmentationPolicy
    val maxContextTurns: Int
    val maxConcurrentTranslations: Int
    val commitDirectlyInRepository: Boolean
    val timeoutMs: Long
    val speakOutputsInParallel: Boolean
    val suppressMicWhileSpeaking: Boolean

    fun resolveDirection(
        controls: InterpreterControlsState,
        initialSpeaker: SpeakerSide,
        isFirstTurnCompleted: Boolean
    ): Triple<LanguageOption, LanguageOption, Boolean>
}

private class FaceToFacePipelineStrategy : RealtimePipelineStrategy {
    override val policy: SegmentationPolicy = FaceToFaceSegmentationPolicy
    override val maxContextTurns: Int = 3
    override val maxConcurrentTranslations: Int = 1
    override val commitDirectlyInRepository: Boolean = true
    override val timeoutMs: Long = 18_000L
    override val speakOutputsInParallel: Boolean = true
    override val suppressMicWhileSpeaking: Boolean = true

    override fun resolveDirection(
        controls: InterpreterControlsState,
        initialSpeaker: SpeakerSide,
        isFirstTurnCompleted: Boolean
    ): Triple<LanguageOption, LanguageOption, Boolean> {
        val src = if (initialSpeaker == SpeakerSide.SPEAKER_A) controls.languageA else controls.languageB
        val dst = if (initialSpeaker == SpeakerSide.SPEAKER_A) controls.languageB else controls.languageA
        // Tras la primera frase (o siempre si está activo), autodetección bilingüe para que hable cualquiera
        val bilingual = isFirstTurnCompleted || controls.isBilingualAutoDetectEnabled
        return Triple(src, dst, bilingual)
    }
}

private class MeetingPipelineStrategy : RealtimePipelineStrategy {
    override val policy: SegmentationPolicy = MeetingSegmentationPolicy
    override val maxContextTurns: Int = 1
    override val maxConcurrentTranslations: Int = 2
    override val commitDirectlyInRepository: Boolean = false
    override val timeoutMs: Long = 12_000L
    override val speakOutputsInParallel: Boolean = false
    override val suppressMicWhileSpeaking: Boolean = false

    override fun resolveDirection(
        controls: InterpreterControlsState,
        initialSpeaker: SpeakerSide,
        isFirstTurnCompleted: Boolean
    ): Triple<LanguageOption, LanguageOption, Boolean> {
        val isDesktopSystemAudio = org.example.project.getPlatform().isDesktop && controls.captureSystemAudioInMeeting
        // En móvil o cuando usa micrófono, activar detección bilingüe para traducir en ambos sentidos automáticamente
        return Triple(controls.languageB, controls.languageA, !isDesktopSystemAudio)
    }
}

class InterpreterViewModel(
    private val interpreterRepository: InterpreterRepository,
    private val apiKeyRepository: ApiKeyRepository,
    private val audioRecorder: AudioRecorder,
    private val speechSynthesizer: SpeechSynthesizer
) : ViewModel() {

    companion object {
        const val AUTO_SILENCE_TIMEOUT_MS: Long = 950L
        private const val MAX_CONCURRENT_TRANSLATIONS: Int = 1
        private const val POST_TTS_ECHO_GUARD_MS: Long = 160L
    }

    private val _uiState = MutableStateFlow<InterpreterUiState>(InterpreterUiState.Idle)
    val uiState: StateFlow<InterpreterUiState> = _uiState.asStateFlow()

    private val _controlsState = MutableStateFlow(
        InterpreterControlsState(
            hasConfiguredApiKey = apiKeyRepository.hasValidKey.value,
            isUsingCustomEndpoint = apiKeyRepository.isUsingCustomEndpoint.value,
            hasBuildConfigKey = apiKeyRepository.hasBuildConfigDefaultKey(),
            hasBuildConfigEndpoint = apiKeyRepository.hasBuildConfigDefaultEndpoint(),
            userOverrideApiKey = apiKeyRepository.getUserOverrideKey(),
            userOverrideEndpointUrl = apiKeyRepository.getUserOverrideEndpointUrl(),
            userOverrideAppToken = apiKeyRepository.getUserOverrideAppToken()
        )
    )
    val controlsState: StateFlow<InterpreterControlsState> = _controlsState.asStateFlow()

    val conversationHistory: StateFlow<List<ConversationTurn>> = interpreterRepository.conversationHistory
    val liveAmplitude: StateFlow<Float> = audioRecorder.amplitude

    private val recordingMutex = Mutex()
    private var activeSpeechJob: Job? = null

    // Jobs y canales del pipeline paralelo unificado (Cara a Cara + Reunión)
    private var pipelineSegmenterJob: Job? = null
    private var pipelineOrderedConsumerJob: Job? = null
    private var pipelineTtsConsumerJob: Job? = null
    private var pipelineTranslationQueue: Channel<Deferred<Result<ConversationTurn>>>? = null
    private var pipelineTtsQueue: Channel<ConversationTurn>? = null

    @Volatile
    private var activeSegmenter: AdaptiveSpeechSegmenter? = null

    @Volatile
    private var activePipelineStrategy: RealtimePipelineStrategy? = null

    @Volatile
    private var activePipelineLimiter: Semaphore? = null

    @Volatile
    private var isPipelineTtsSpeaking: Boolean = false

    @Volatile
    private var echoGuardMark: TimeSource.Monotonic.ValueTimeMark? = null

    @Volatile
    private var isFirstConversationTurnCompleted: Boolean = false

    @Volatile
    private var activeConversationSpeaker: SpeakerSide = SpeakerSide.SPEAKER_A

    init {
        viewModelScope.launch {
            apiKeyRepository.hasValidKey.collect { valid ->
                _controlsState.update {
                    it.copy(
                        hasConfiguredApiKey = valid,
                        isUsingCustomEndpoint = apiKeyRepository.isUsingCustomEndpoint.value,
                        hasBuildConfigKey = apiKeyRepository.hasBuildConfigDefaultKey(),
                        hasBuildConfigEndpoint = apiKeyRepository.hasBuildConfigDefaultEndpoint(),
                        userOverrideApiKey = apiKeyRepository.getUserOverrideKey(),
                        userOverrideEndpointUrl = apiKeyRepository.getUserOverrideEndpointUrl(),
                        userOverrideAppToken = apiKeyRepository.getUserOverrideAppToken()
                    )
                }
            }
        }
    }

    fun selectLanguageA(language: LanguageOption) {
        _controlsState.update { state ->
            if (language.code == state.languageB.code) {
                state.copy(languageA = language, languageB = state.languageA)
            } else {
                state.copy(languageA = language)
            }
        }
    }

    fun selectLanguageB(language: LanguageOption) {
        _controlsState.update { state ->
            if (language.code == state.languageA.code) {
                state.copy(languageB = language, languageA = state.languageB)
            } else {
                state.copy(languageB = language)
            }
        }
    }

    fun swapLanguages() {
        _controlsState.update { state ->
            state.copy(
                languageA = state.languageB,
                languageB = state.languageA
            )
        }
    }

    fun setInteractionMode(mode: MicInteractionMode) {
        _controlsState.update { it.copy(interactionMode = mode) }
    }

    fun toggleAutoSilenceSubmit() {
        _controlsState.update {
            it.copy(isAutoSilenceSubmitEnabled = !it.isAutoSilenceSubmitEnabled)
        }
    }

    fun toggleContinuousLoop() {
        if (_controlsState.value.isContinuousLoopEnabled) {
            stopContinuousLoop()
        } else {
            onTapToggleMic(SpeakerSide.SPEAKER_A)
        }
    }

    fun stopContinuousLoop() {
        cancelRealtimePipeline()
        stopSpeaking()
        _controlsState.update {
            it.copy(
                isContinuousLoopEnabled = false,
                isTranslatingLiveChunk = false,
                silenceAutoSendProgress = 0f
            )
        }
        viewModelScope.launch {
            recordingMutex.withLock {
                runCatching { audioRecorder.stopRecording() }
                if (_uiState.value is InterpreterUiState.Recording ||
                    _uiState.value is InterpreterUiState.Processing
                ) {
                    _uiState.value = InterpreterUiState.Idle
                }
            }
        }
    }

    fun toggleDesktopFloatingMode() {
        _controlsState.update { it.copy(isDesktopFloatingMode = !it.isDesktopFloatingMode) }
    }

    fun toggleMirrorMode() {
        _controlsState.update { it.copy(isMirrorModeEnabled = !it.isMirrorModeEnabled) }
    }

    fun toggleAutoSpeak() {
        _controlsState.update { it.copy(isAutoSpeakEnabled = !it.isAutoSpeakEnabled) }
    }

    fun openSettingsDialog() {
        _controlsState.update {
            it.copy(
                isSettingsDialogOpen = true,
                userOverrideApiKey = apiKeyRepository.getUserOverrideKey(),
                userOverrideEndpointUrl = apiKeyRepository.getUserOverrideEndpointUrl(),
                userOverrideAppToken = apiKeyRepository.getUserOverrideAppToken(),
                hasBuildConfigKey = apiKeyRepository.hasBuildConfigDefaultKey(),
                hasBuildConfigEndpoint = apiKeyRepository.hasBuildConfigDefaultEndpoint()
            )
        }
    }

    fun closeSettingsDialog() {
        _controlsState.update { it.copy(isSettingsDialogOpen = false) }
    }

    fun saveApiKey(newKey: String) {
        apiKeyRepository.saveUserApiKey(newKey)
        refreshConfigInState(closeDialog = true)
    }

    fun saveEndpointConfig(endpointUrl: String, appToken: String) {
        apiKeyRepository.saveEndpointConfig(endpointUrl, appToken)
        refreshConfigInState(closeDialog = true)
    }

    fun clearUserApiKey() {
        apiKeyRepository.clearUserApiKey()
        refreshConfigInState(closeDialog = false)
    }

    fun clearEndpointConfig() {
        apiKeyRepository.clearEndpointConfig()
        refreshConfigInState(closeDialog = false)
    }

    private fun refreshConfigInState(closeDialog: Boolean) {
        _controlsState.update {
            it.copy(
                isSettingsDialogOpen = if (closeDialog) false else it.isSettingsDialogOpen,
                hasConfiguredApiKey = apiKeyRepository.hasValidKey.value,
                isUsingCustomEndpoint = apiKeyRepository.isUsingCustomEndpoint.value,
                userOverrideApiKey = apiKeyRepository.getUserOverrideKey(),
                userOverrideEndpointUrl = apiKeyRepository.getUserOverrideEndpointUrl(),
                userOverrideAppToken = apiKeyRepository.getUserOverrideAppToken()
            )
        }
        if (_uiState.value is InterpreterUiState.Error && apiKeyRepository.hasValidKey.value) {
            _uiState.value = InterpreterUiState.Idle
        }
    }

    fun dismissError() {
        if (_uiState.value is InterpreterUiState.Error) {
            _uiState.value = InterpreterUiState.Idle
        }
    }

    fun setMeetingCaptureSystemAudio(captureSystemAudio: Boolean) {
        if (_controlsState.value.captureSystemAudioInMeeting == captureSystemAudio) return
        _controlsState.update { it.copy(captureSystemAudioInMeeting = captureSystemAudio) }

        if (_controlsState.value.isMeetingLiveModeActive) {
            viewModelScope.launch {
                recordingMutex.withLock {
                    if (!_controlsState.value.isMeetingLiveModeActive) return@withLock
                    try {
                        audioRecorder.startRecording(captureSystemAudio = captureSystemAudio)
                        activeSegmenter?.resetSegmentTimers()
                        _uiState.value = InterpreterUiState.Recording(SpeakerSide.SPEAKER_B)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _uiState.value = InterpreterUiState.Error(
                            e.message ?: "No se pudo cambiar la fuente de audio de la llamada."
                        )
                    }
                }
            }
        }
    }

    fun toggleMeetingLiveMode() {
        if (_controlsState.value.isMeetingLiveModeActive) {
            stopMeetingLiveMode()
        } else {
            startMeetingLiveMode()
        }
    }

    fun startMeetingLiveMode() {
        if (_controlsState.value.isMeetingLiveModeActive) return
        if (!ensureApiKeyConfiguredOrPrompt()) return

        viewModelScope.launch {
            if (!audioRecorder.hasPermission()) {
                val granted = audioRecorder.ensurePermission()
                if (!granted) {
                    _uiState.value = InterpreterUiState.Error(
                        "Permiso de micrófono denegado para escuchar la reunión."
                    )
                    return@launch
                }
            }

            cancelRealtimePipeline()
            speechSynthesizer.stop()
            val captureSystem = _controlsState.value.captureSystemAudioInMeeting
            _controlsState.update {
                it.copy(
                    isMeetingLiveModeActive = true,
                    isTranslatingMeetingChunk = false,
                    isTranslatingLiveChunk = false,
                    isContinuousLoopEnabled = false,
                    silenceAutoSendProgress = 0f
                )
            }

            recordingMutex.withLock {
                try {
                    runCatching { audioRecorder.stopRecording() }
                    audioRecorder.startRecording(captureSystemAudio = captureSystem)
                    _uiState.value = InterpreterUiState.Recording(SpeakerSide.SPEAKER_B)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _controlsState.update {
                        it.copy(
                            isMeetingLiveModeActive = false,
                            isTranslatingMeetingChunk = false
                        )
                    }
                    _uiState.value = InterpreterUiState.Error(
                        e.message ?: "No se pudo iniciar la escucha de la reunión."
                    )
                    return@launch
                }
            }

            launchRealtimePipeline(
                strategy = MeetingPipelineStrategy(),
                initialSpeaker = SpeakerSide.SPEAKER_B,
                isMeetingMode = true
            )
        }
    }

    fun stopMeetingLiveMode() {
        cancelRealtimePipeline()
        _controlsState.update {
            it.copy(
                isMeetingLiveModeActive = false,
                isTranslatingMeetingChunk = false,
                isTranslatingLiveChunk = false,
                isDesktopFloatingMode = false,
                silenceAutoSendProgress = 0f
            )
        }
        viewModelScope.launch {
            recordingMutex.withLock {
                runCatching { audioRecorder.stopRecording() }
                if (_uiState.value is InterpreterUiState.Recording) {
                    _uiState.value = InterpreterUiState.Idle
                }
            }
        }
    }

    fun onPushToTalkStart(speaker: SpeakerSide) = onTapToggleMic(speaker)

    fun onPushToTalkRelease(speaker: SpeakerSide) = Unit

    /**
     * Único modo conversacional en tiempo real para Intérprete y Cara a Cara:
     * - Al tocar una tarjeta inicia la escucha con calibración adaptativa de ruido.
     * - Fragmenta frases al vuelo y traduce en paralelo mientras ya va reproduciendo por voz lo anterior.
     * - Tras la primera traducción, ambos lados quedan abiertos para que hable cualquiera.
     */
    fun onTapToggleMic(speaker: SpeakerSide) {
        if (_controlsState.value.isMeetingLiveModeActive) return

        // Si el usuario toca mientras está hablando la voz TTS, interrumpir el TTS de inmediato para escucharle
        if (isPipelineTtsSpeaking || _uiState.value is InterpreterUiState.Speaking) {
            speechSynthesizer.stop()
            isPipelineTtsSpeaking = false
            echoGuardMark = null
            _controlsState.update { it.copy(activeSpeakingTurnId = null) }
            if (_controlsState.value.isContinuousLoopEnabled) {
                viewModelScope.launch {
                    runCatching { audioRecorder.drainRecordedWavSegment(overlapTailMs = 0) }
                    activeSegmenter?.resetSegmentTimers()
                }
                return
            }
        }

        if (_controlsState.value.isContinuousLoopEnabled) {
            val segmenter = activeSegmenter
            if (segmenter != null && segmenter.hasVoiceInSegment) {
                // El usuario ya dijo algo y tocó para enviar ese fragmento al instante sin esperar pausa
                viewModelScope.launch {
                    val wavChunk = audioRecorder.drainRecordedWavSegment(overlapTailMs = 0)
                    segmenter.resetSegmentTimers()
                    _controlsState.update { it.copy(silenceAutoSendProgress = 0f) }
                    enqueueFragmentForTranslation(
                        wavChunk = wavChunk,
                        strategy = activePipelineStrategy ?: FaceToFacePipelineStrategy(),
                        speaker = activeConversationSpeaker,
                        isMeetingMode = false,
                        concurrencyLimiter = activePipelineLimiter ?: Semaphore(MAX_CONCURRENT_TRANSLATIONS)
                    )
                }
            } else {
                stopContinuousLoop()
            }
            return
        }

        if (!ensureApiKeyConfiguredOrPrompt()) return

        viewModelScope.launch {
            if (!audioRecorder.hasPermission()) {
                val granted = audioRecorder.ensurePermission()
                if (!granted) {
                    _uiState.value = InterpreterUiState.Error(
                        "Permiso de micrófono denegado. Concédelo para traducir en tiempo real."
                    )
                    return@launch
                }
            }

            stopSpeaking()
            isFirstConversationTurnCompleted = false
            activeConversationSpeaker = speaker

            _controlsState.update {
                it.copy(
                    isContinuousLoopEnabled = true,
                    isAutoSilenceSubmitEnabled = true,
                    isTranslatingLiveChunk = false,
                    interactionMode = MicInteractionMode.TAP_TO_TOGGLE
                )
            }

            recordingMutex.withLock {
                try {
                    audioRecorder.startRecording(captureSystemAudio = false)
                    _uiState.value = InterpreterUiState.Recording(
                        speaker = speaker,
                        isOpenToBothSpeakers = false
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _controlsState.update { it.copy(isContinuousLoopEnabled = false) }
                    _uiState.value = InterpreterUiState.Error(
                        e.message ?: "No fue posible iniciar la captura del micrófono."
                    )
                    return@launch
                }
            }

            launchRealtimePipeline(
                strategy = FaceToFacePipelineStrategy(),
                initialSpeaker = speaker,
                isMeetingMode = false
            )
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun launchRealtimePipeline(
        strategy: RealtimePipelineStrategy,
        initialSpeaker: SpeakerSide,
        isMeetingMode: Boolean
    ) {
        cancelRealtimePipeline()

        val translationQueue = Channel<Deferred<Result<ConversationTurn>>>(Channel.UNLIMITED)
        val ttsQueue = Channel<ConversationTurn>(Channel.UNLIMITED)
        val concurrencyLimiter = Semaphore(strategy.maxConcurrentTranslations.coerceAtLeast(1))
        val segmenter = AdaptiveSpeechSegmenter(strategy.policy)

        pipelineTranslationQueue = translationQueue
        pipelineTtsQueue = ttsQueue
        activeSegmenter = segmenter
        activePipelineStrategy = strategy
        activePipelineLimiter = concurrencyLimiter

        var inFlightCount = 0
        var consecutiveTransientFailures = 0

        // 1) Consumidor de Voz TTS en paralelo: reproduce la frase N mientras N+1 se sigue traduciendo y N+2 capturando
        if (strategy.speakOutputsInParallel) {
            pipelineTtsConsumerJob = viewModelScope.launch {
                for (turn in ttsQueue) {
                    if (!_controlsState.value.isContinuousLoopEnabled) break
                    if (!_controlsState.value.isAutoSpeakEnabled) continue

                    isPipelineTtsSpeaking = true
                    _controlsState.update { it.copy(activeSpeakingTurnId = turn.id) }
                    try {
                        speechSynthesizer.speak(
                            text = turn.translatedText,
                            languageTag = turn.targetLanguage.bcp47Tag
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                    } finally {
                        // Drenar cualquier eco del altavoz antes de reabrir la escucha del micrófono
                        runCatching { audioRecorder.drainRecordedWavSegment(overlapTailMs = 0) }
                        activeSegmenter?.resetSegmentTimers()
                        echoGuardMark = TimeSource.Monotonic.markNow() + POST_TTS_ECHO_GUARD_MS.milliseconds
                        isPipelineTtsSpeaking = false
                        _controlsState.update { cur ->
                            if (cur.activeSpeakingTurnId == turn.id) cur.copy(activeSpeakingTurnId = null) else cur
                        }
                    }
                }
            }
        }

        // 2) Consumidor ordenado FIFO de resultados traducidos (preserva orden exacto de diálogo)
        pipelineOrderedConsumerJob = viewModelScope.launch {
            try {
                for (deferredTurn in translationQueue) {
                    val activeFlag = if (isMeetingMode) {
                        _controlsState.value.isMeetingLiveModeActive
                    } else {
                        _controlsState.value.isContinuousLoopEnabled
                    }
                    if (!activeFlag) break

                    inFlightCount++
                    _controlsState.update {
                        if (isMeetingMode) {
                            it.copy(isTranslatingMeetingChunk = true)
                        } else {
                            it.copy(isTranslatingLiveChunk = true)
                        }
                    }

                    val result = try {
                        deferredTurn.await()
                    } finally {
                        inFlightCount = (inFlightCount - 1).coerceAtLeast(0)
                        if (inFlightCount == 0 && translationQueue.isEmpty) {
                            _controlsState.update {
                                if (isMeetingMode) {
                                    it.copy(isTranslatingMeetingChunk = false)
                                } else {
                                    it.copy(isTranslatingLiveChunk = false)
                                }
                            }
                        }
                    }

                    result.fold(
                        onSuccess = { rawTurn ->
                            consecutiveTransientFailures = 0
                            val turn = if (strategy.commitDirectlyInRepository) {
                                rawTurn
                            } else {
                                interpreterRepository.appendTurnToHistory(rawTurn)
                            }
                            if (isMeetingMode) {
                                if (_controlsState.value.isMeetingLiveModeActive &&
                                    _uiState.value !is InterpreterUiState.Recording
                                ) {
                                    _uiState.value = InterpreterUiState.Recording(SpeakerSide.SPEAKER_B)
                                }
                            } else {
                                isFirstConversationTurnCompleted = true
                                val currentUi = _uiState.value
                                if (currentUi is InterpreterUiState.Recording && !currentUi.isOpenToBothSpeakers) {
                                    _uiState.value = currentUi.copy(isOpenToBothSpeakers = true)
                                }
                                if (strategy.speakOutputsInParallel && _controlsState.value.isAutoSpeakEnabled) {
                                    ttsQueue.trySend(turn)
                                }
                            }
                        },
                        onFailure = { error ->
                            val msg = error.message.orEmpty()
                            val isSilentClip = msg.contains("No se detectó voz", ignoreCase = true) ||
                                msg.contains("Grabación muy corta", ignoreCase = true)
                            val isTransientSegmentDelay = msg.contains("Tiempo agotado", ignoreCase = true) ||
                                msg.contains("429", ignoreCase = true) ||
                                msg.contains("503", ignoreCase = true)

                            if (isSilentClip) {
                                // Ignorar fragmentos sin voz
                            } else if (isMeetingMode && isTransientSegmentDelay) {
                                consecutiveTransientFailures++
                                // En subtítulos en vivo, un timeout aislado se descarta sin bloquear; solo avisar si persiste 3 veces seguidas
                                if (consecutiveTransientFailures >= 3) {
                                    _uiState.value = InterpreterUiState.Error(
                                        "La red o Gemini están saturados en este momento. Seguimos intentando..."
                                    )
                                }
                            } else {
                                _uiState.value = InterpreterUiState.Error(
                                    msg.ifBlank { "Error al traducir segmento en tiempo real." }
                                )
                            }
                        }
                    )
                }
            } finally {
                _controlsState.update {
                    it.copy(
                        isTranslatingMeetingChunk = false,
                        isTranslatingLiveChunk = false
                    )
                }
            }
        }

        // 3) Productor continuo con segmentación adaptativa al ruido ambiental
        pipelineSegmenterJob = viewModelScope.launch {
            while (isActive) {
                val stillActive = if (isMeetingMode) {
                    _controlsState.value.isMeetingLiveModeActive
                } else {
                    _controlsState.value.isContinuousLoopEnabled
                }
                if (!stillActive) break

                delay(strategy.policy.pollIntervalMs)

                val guard = echoGuardMark
                val inPostTtsGuard = guard != null && guard.hasNotPassedNow()
                val suppressForEcho = strategy.suppressMicWhileSpeaking &&
                    (isPipelineTtsSpeaking || inPostTtsGuard)

                if (suppressForEcho) {
                    if (_controlsState.value.silenceAutoSendProgress != 0f) {
                        _controlsState.update { it.copy(silenceAutoSendProgress = 0f) }
                    }
                    continue
                }

                when (val decision = segmenter.step(liveAmplitude.value, suppressDetection = false)) {
                    is SegmenterDecision.Continue -> {
                        if (!isMeetingMode) {
                            val progress = segmenter.silenceProgress
                            if (_controlsState.value.silenceAutoSendProgress != progress) {
                                _controlsState.update { it.copy(silenceAutoSendProgress = progress) }
                            }
                        }
                    }

                    is SegmenterDecision.FlushSegment -> {
                        if (!isMeetingMode && _controlsState.value.silenceAutoSendProgress != 0f) {
                            _controlsState.update { it.copy(silenceAutoSendProgress = 0f) }
                        }
                        val wavChunk = audioRecorder.drainRecordedWavSegment(overlapTailMs = decision.overlapTailMs)
                        enqueueFragmentForTranslation(
                            wavChunk = wavChunk,
                            strategy = strategy,
                            speaker = initialSpeaker,
                            isMeetingMode = isMeetingMode,
                            concurrencyLimiter = concurrencyLimiter
                        )
                    }

                    is SegmenterDecision.ResetIdlePreroll -> {
                        audioRecorder.drainRecordedWavSegment(overlapTailMs = decision.overlapTailMs)
                    }
                }
            }
        }
    }

    private fun enqueueFragmentForTranslation(
        wavChunk: ByteArray,
        strategy: RealtimePipelineStrategy,
        speaker: SpeakerSide,
        isMeetingMode: Boolean,
        concurrencyLimiter: Semaphore = Semaphore(MAX_CONCURRENT_TRANSLATIONS)
    ) {
        val queue = pipelineTranslationQueue ?: return
        val snapshot = _controlsState.value
        val (srcLang, dstLang, bilingual) = strategy.resolveDirection(
            controls = snapshot,
            initialSpeaker = speaker,
            isFirstTurnCompleted = isFirstConversationTurnCompleted
        )

        val deferred = viewModelScope.async {
            concurrencyLimiter.withPermit {
                try {
                    withTimeout(strategy.timeoutMs) {
                        interpreterRepository.interpretAudio(
                            wavBytes = wavChunk,
                            speaker = speaker,
                            sourceLanguage = srcLang,
                            targetLanguage = dstLang,
                            autoDetectBilingual = bilingual,
                            maxContextTurns = strategy.maxContextTurns,
                            commitToHistory = strategy.commitDirectlyInRepository
                        )
                    }
                } catch (_: TimeoutCancellationException) {
                    Result.failure(
                        IllegalStateException("Tiempo agotado en un fragmento (${strategy.timeoutMs / 1000}s). Continuando...")
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }

        _controlsState.update {
            if (isMeetingMode) it.copy(isTranslatingMeetingChunk = true) else it.copy(isTranslatingLiveChunk = true)
        }
        queue.trySend(deferred)
    }

    private fun cancelRealtimePipeline() {
        pipelineSegmenterJob?.cancel()
        pipelineSegmenterJob = null
        pipelineOrderedConsumerJob?.cancel()
        pipelineOrderedConsumerJob = null
        pipelineTtsConsumerJob?.cancel()
        pipelineTtsConsumerJob = null
        pipelineTranslationQueue?.close()
        pipelineTranslationQueue = null
        pipelineTtsQueue?.close()
        pipelineTtsQueue = null
        activeSegmenter = null
        activePipelineStrategy = null
        activePipelineLimiter = null
        isPipelineTtsSpeaking = false
        echoGuardMark = null
    }

    fun replayTurnAudio(turn: ConversationTurn) {
        if (_controlsState.value.isMeetingLiveModeActive) return
        if (_uiState.value is InterpreterUiState.Speaking && _controlsState.value.activeSpeakingTurnId == turn.id) {
            stopSpeaking()
            return
        }
        speakTurnInternal(turn)
    }

    fun stopSpeaking() {
        activeSpeechJob?.cancel()
        activeSpeechJob = null
        speechSynthesizer.stop()
        isPipelineTtsSpeaking = false
        _controlsState.update { it.copy(activeSpeakingTurnId = null) }
        if (_uiState.value is InterpreterUiState.Speaking) {
            _uiState.value = InterpreterUiState.Idle
        }
    }

    fun clearConversation() {
        if (_uiState.value is InterpreterUiState.Recording || _uiState.value is InterpreterUiState.Processing) {
            return
        }
        stopSpeaking()
        interpreterRepository.clearSession()
        isFirstConversationTurnCompleted = false
        _uiState.value = InterpreterUiState.Idle
    }

    private fun ensureApiKeyConfiguredOrPrompt(): Boolean {
        if (apiKeyRepository.hasValidKey.value) return true
        _controlsState.update { it.copy(isSettingsDialogOpen = true) }
        _uiState.value = InterpreterUiState.Error(
            "Configura un Endpoint con Token o tu GEMINI_API_KEY en Ajustes para comenzar."
        )
        return false
    }

    private fun speakTurnInternal(turn: ConversationTurn) {
        activeSpeechJob?.cancel()
        speechSynthesizer.stop()
        val wasRecording = _uiState.value is InterpreterUiState.Recording
        if (!wasRecording) {
            _uiState.value = InterpreterUiState.Speaking
        }
        _controlsState.update { it.copy(activeSpeakingTurnId = turn.id) }

        activeSpeechJob = viewModelScope.launch {
            isPipelineTtsSpeaking = true
            try {
                speechSynthesizer.speak(
                    text = turn.translatedText,
                    languageTag = turn.targetLanguage.bcp47Tag
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            } finally {
                isPipelineTtsSpeaking = false
                echoGuardMark = TimeSource.Monotonic.markNow() + POST_TTS_ECHO_GUARD_MS.milliseconds
                _controlsState.update { current ->
                    if (current.activeSpeakingTurnId == turn.id) {
                        current.copy(activeSpeakingTurnId = null)
                    } else {
                        current
                    }
                }
                if (_uiState.value is InterpreterUiState.Speaking) {
                    _uiState.value = InterpreterUiState.Idle
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cancelRealtimePipeline()
        activeSpeechJob?.cancel()
        audioRecorder.release()
        speechSynthesizer.release()
    }
}
