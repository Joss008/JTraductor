package org.example.project.presentation.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.example.project.domain.model.MicInteractionMode
import org.example.project.domain.model.SpeakerSide
import org.example.project.getPlatform
import org.example.project.presentation.InterpreterUiState
import org.example.project.presentation.InterpreterViewModel
import org.example.project.presentation.theme.JTraductorPalette
import org.example.project.presentation.ui.components.ApiKeySettingsDialog
import org.example.project.presentation.ui.components.CobaltSidebar
import org.example.project.presentation.ui.components.DashboardSection
import org.example.project.presentation.ui.components.ErrorStatusBanner
import org.example.project.presentation.ui.components.MobileBottomNavBar
import org.example.project.presentation.ui.components.rememberRecordingElapsedMillis
import org.example.project.presentation.ui.screens.FaceToFaceScreen
import org.example.project.presentation.ui.screens.HistoryScreen
import org.example.project.presentation.ui.screens.InterpreterDashboardScreen
import org.example.project.presentation.ui.screens.MeetingLiveScreen
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun InterpreterScreen(
    viewModel: InterpreterViewModel = koinViewModel(),
    onDesktopFloatingModeChanged: (Boolean) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val controlsState by viewModel.controlsState.collectAsStateWithLifecycle()
    val conversationHistory by viewModel.conversationHistory.collectAsStateWithLifecycle()
    val liveAmplitude by viewModel.liveAmplitude.collectAsStateWithLifecycle()

    val elapsedRecordingMillis = rememberRecordingElapsedMillis(uiState)
    val platform = remember { getPlatform() }
    val rootFocusRequester = remember { FocusRequester() }
    var activeKeyboardSpeaker by remember { mutableStateOf<SpeakerSide?>(null) }
    var selectedSection by remember { mutableStateOf(DashboardSection.INTERPRETER) }

    LaunchedEffect(platform.isDesktop, controlsState.isSettingsDialogOpen) {
        if (platform.isDesktop && !controlsState.isSettingsDialogOpen) {
            runCatching { rootFocusRequester.requestFocus() }
        } else {
            activeKeyboardSpeaker = null
        }
    }

    LaunchedEffect(controlsState.isDesktopFloatingMode) {
        onDesktopFloatingModeChanged(controlsState.isDesktopFloatingMode)
    }

    val desktopKeyModifier = if (platform.isDesktop && !controlsState.isSettingsDialogOpen) {
        Modifier
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                when (event.key) {
                    Key.Spacebar -> {
                        when (event.type) {
                            KeyEventType.KeyDown -> {
                                if (controlsState.interactionMode == MicInteractionMode.PUSH_TO_TALK) {
                                    if (activeKeyboardSpeaker == null) {
                                        activeKeyboardSpeaker = SpeakerSide.SPEAKER_A
                                        viewModel.onPushToTalkStart(SpeakerSide.SPEAKER_A)
                                    }
                                } else if (activeKeyboardSpeaker == null) {
                                    activeKeyboardSpeaker = SpeakerSide.SPEAKER_A
                                    viewModel.onTapToggleMic(SpeakerSide.SPEAKER_A)
                                }
                                true
                            }
                            KeyEventType.KeyUp -> {
                                if (controlsState.interactionMode == MicInteractionMode.PUSH_TO_TALK &&
                                    activeKeyboardSpeaker == SpeakerSide.SPEAKER_A
                                ) {
                                    activeKeyboardSpeaker = null
                                    viewModel.onPushToTalkRelease(SpeakerSide.SPEAKER_A)
                                } else if (activeKeyboardSpeaker == SpeakerSide.SPEAKER_A) {
                                    activeKeyboardSpeaker = null
                                }
                                true
                            }
                            else -> false
                        }
                    }
                    Key.ShiftLeft, Key.ShiftRight -> {
                        when (event.type) {
                            KeyEventType.KeyDown -> {
                                if (controlsState.interactionMode == MicInteractionMode.PUSH_TO_TALK) {
                                    if (activeKeyboardSpeaker == null) {
                                        activeKeyboardSpeaker = SpeakerSide.SPEAKER_B
                                        viewModel.onPushToTalkStart(SpeakerSide.SPEAKER_B)
                                    }
                                } else if (activeKeyboardSpeaker == null) {
                                    activeKeyboardSpeaker = SpeakerSide.SPEAKER_B
                                    viewModel.onTapToggleMic(SpeakerSide.SPEAKER_B)
                                }
                                true
                            }
                            KeyEventType.KeyUp -> {
                                if (controlsState.interactionMode == MicInteractionMode.PUSH_TO_TALK &&
                                    activeKeyboardSpeaker == SpeakerSide.SPEAKER_B
                                ) {
                                    activeKeyboardSpeaker = null
                                    viewModel.onPushToTalkRelease(SpeakerSide.SPEAKER_B)
                                } else if (activeKeyboardSpeaker == SpeakerSide.SPEAKER_B) {
                                    activeKeyboardSpeaker = null
                                }
                                true
                            }
                            else -> false
                        }
                    }
                    Key.Escape -> {
                        if (event.type == KeyEventType.KeyDown) {
                            if (controlsState.isContinuousLoopEnabled) {
                                viewModel.stopContinuousLoop()
                                true
                            } else if (uiState is InterpreterUiState.Speaking) {
                                viewModel.stopSpeaking()
                                true
                            } else {
                                false
                            }
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(JTraductorPalette.DeepBackground)
            .safeDrawingPadding()
            .then(desktopKeyModifier)
    ) {
        val showSidebar = maxWidth >= 620.dp && !controlsState.isDesktopFloatingMode
        val isSidebarExpanded = maxWidth >= 920.dp
        val isWideContent = maxWidth >= 820.dp

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (showSidebar) 14.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (showSidebar) {
                CobaltSidebar(
                    selectedSection = selectedSection,
                    historyCount = conversationHistory.size,
                    hasConfiguredApiKey = controlsState.hasConfiguredApiKey,
                    isUsingCustomEndpoint = controlsState.isUsingCustomEndpoint,
                    isExpanded = isSidebarExpanded,
                    onSelectSection = { section ->
                        if (controlsState.isMeetingLiveModeActive && section != DashboardSection.MEETING_LIVE) {
                            viewModel.stopMeetingLiveMode()
                        }
                        if (controlsState.isContinuousLoopEnabled &&
                            (section == DashboardSection.MEETING_LIVE || section == DashboardSection.HISTORY)
                        ) {
                            viewModel.stopContinuousLoop()
                        }
                        selectedSection = section
                    },
                    onOpenSettingsDialog = viewModel::openSettingsDialog
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AnimatedVisibility(
                        visible = uiState is InterpreterUiState.Error,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val errorMessage = (uiState as? InterpreterUiState.Error)?.message.orEmpty()
                        ErrorStatusBanner(
                            message = errorMessage,
                            showApiKeyAction = !controlsState.hasConfiguredApiKey,
                            onOpenSettings = viewModel::openSettingsDialog,
                            onDismiss = viewModel::dismissError
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedSection) {
                            DashboardSection.INTERPRETER -> {
                                InterpreterDashboardScreen(
                                    uiState = uiState,
                                    controlsState = controlsState,
                                    conversationHistory = conversationHistory,
                                    liveAmplitude = liveAmplitude,
                                    elapsedRecordingMillis = elapsedRecordingMillis,
                                    isWideContent = isWideContent,
                                    isDesktop = platform.isDesktop,
                                    isAndroid = platform.isAndroid,
                                    onSelectLanguageA = viewModel::selectLanguageA,
                                    onSelectLanguageB = viewModel::selectLanguageB,
                                    onSwapLanguages = viewModel::swapLanguages,
                                    onTapToggleMic = viewModel::onTapToggleMic,
                                    onReplayTurn = viewModel::replayTurnAudio,
                                    onClearConversation = viewModel::clearConversation,
                                    onStopSpeaking = viewModel::stopSpeaking,
                                    onStopContinuousLoop = viewModel::stopContinuousLoop,
                                    onOpenMirrorMode = { selectedSection = DashboardSection.FACE_TO_FACE },
                                    onOpenSettings = viewModel::openSettingsDialog
                                )
                            }

                            DashboardSection.FACE_TO_FACE -> {
                                FaceToFaceScreen(
                                    uiState = uiState,
                                    controlsState = controlsState,
                                    conversationHistory = conversationHistory,
                                    liveAmplitude = liveAmplitude,
                                    elapsedRecordingMillis = elapsedRecordingMillis,
                                    onSelectLanguageA = viewModel::selectLanguageA,
                                    onSelectLanguageB = viewModel::selectLanguageB,
                                    onSwapLanguages = viewModel::swapLanguages,
                                    onTapToggleMic = viewModel::onTapToggleMic,
                                    onStopContinuousLoop = viewModel::stopContinuousLoop,
                                    onReplayTurn = viewModel::replayTurnAudio
                                )
                            }

                            DashboardSection.MEETING_LIVE -> {
                                MeetingLiveScreen(
                                    uiState = uiState,
                                    controlsState = controlsState,
                                    conversationHistory = conversationHistory,
                                    liveAmplitude = liveAmplitude,
                                    isDesktop = platform.isDesktop,
                                    onSelectLanguageA = viewModel::selectLanguageA,
                                    onSelectLanguageB = viewModel::selectLanguageB,
                                    onSwapLanguages = viewModel::swapLanguages,
                                    onSetCaptureSystemAudio = viewModel::setMeetingCaptureSystemAudio,
                                    onToggleMeetingLive = viewModel::toggleMeetingLiveMode,
                                    onToggleDesktopFloating = viewModel::toggleDesktopFloatingMode,
                                    onReplayTurn = viewModel::replayTurnAudio,
                                    onOpenSettings = viewModel::openSettingsDialog
                                )
                            }

                            DashboardSection.HISTORY -> {
                                HistoryScreen(
                                    turns = conversationHistory,
                                    activeSpeakingTurnId = controlsState.activeSpeakingTurnId,
                                    hasApiKey = controlsState.hasConfiguredApiKey,
                                    onReplayTurn = viewModel::replayTurnAudio,
                                    onClearConversation = viewModel::clearConversation,
                                    onOpenSettings = viewModel::openSettingsDialog
                                )
                            }

                            DashboardSection.SETTINGS -> Unit
                        }
                    }

                    if (!showSidebar && !controlsState.isDesktopFloatingMode) {
                        MobileBottomNavBar(
                            selectedSection = selectedSection,
                            historyCount = conversationHistory.size,
                            onSelectSection = { section ->
                                if (controlsState.isMeetingLiveModeActive && section != DashboardSection.MEETING_LIVE) {
                                    viewModel.stopMeetingLiveMode()
                                }
                                if (controlsState.isContinuousLoopEnabled &&
                                    (section == DashboardSection.MEETING_LIVE || section == DashboardSection.HISTORY)
                                ) {
                                    viewModel.stopContinuousLoop()
                                }
                                selectedSection = section
                            }
                        )
                    }
                }
            }
        }

        if (controlsState.isSettingsDialogOpen) {
            ApiKeySettingsDialog(
                initialUserKey = controlsState.userOverrideApiKey,
                initialEndpointUrl = controlsState.userOverrideEndpointUrl,
                initialAppToken = controlsState.userOverrideAppToken,
                hasBuildConfigDefault = controlsState.hasBuildConfigKey,
                hasBuildConfigEndpoint = controlsState.hasBuildConfigEndpoint,
                isAutoSpeakEnabled = controlsState.isAutoSpeakEnabled,
                onToggleAutoSpeak = viewModel::toggleAutoSpeak,
                onSaveEndpointConfig = viewModel::saveEndpointConfig,
                onClearEndpointConfig = viewModel::clearEndpointConfig,
                onSaveKey = viewModel::saveApiKey,
                onClearUserKey = viewModel::clearUserApiKey,
                onDismiss = viewModel::closeSettingsDialog
            )
        }
    }
}
