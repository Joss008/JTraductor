package org.example.project.presentation

import org.example.project.domain.model.LanguageOption
import org.example.project.domain.model.MicInteractionMode

data class InterpreterControlsState(
    val languageA: LanguageOption = LanguageOption.SPANISH,
    val languageB: LanguageOption = LanguageOption.ENGLISH,
    val availableLanguages: List<LanguageOption> = LanguageOption.SUPPORTED_LANGUAGES,
    val interactionMode: MicInteractionMode = MicInteractionMode.TAP_TO_TOGGLE,
    val isAutoSilenceSubmitEnabled: Boolean = true,
    val isContinuousLoopEnabled: Boolean = false,
    val isBilingualAutoDetectEnabled: Boolean = true,
    val isMeetingLiveModeActive: Boolean = false,
    val captureSystemAudioInMeeting: Boolean = true,
    val isTranslatingMeetingChunk: Boolean = false,
    val isTranslatingLiveChunk: Boolean = false,
    val isDesktopFloatingMode: Boolean = false,
    val silenceAutoSendProgress: Float = 0f,
    val isMirrorModeEnabled: Boolean = false,
    val isAutoSpeakEnabled: Boolean = true,
    val activeSpeakingTurnId: String? = null,
    val isSettingsDialogOpen: Boolean = false,
    val hasConfiguredApiKey: Boolean = false,
    val isUsingCustomEndpoint: Boolean = false,
    val hasBuildConfigKey: Boolean = false,
    val hasBuildConfigEndpoint: Boolean = false,
    val userOverrideApiKey: String = "",
    val userOverrideEndpointUrl: String = "",
    val userOverrideAppToken: String = ""
)
