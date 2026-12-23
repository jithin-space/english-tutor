package io.github.jithinspace.englishtutor.ui.conversation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackViewModel
import io.github.jithinspace.englishtutor.ui.plan.PlanSheet
import io.github.jithinspace.englishtutor.ui.theme.LocalTutorName
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.topic.TopicSheet
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun ConversationScreen(
    onOpenSettings: () -> Unit,
    onHome: () -> Unit,
    onOpenProgress: () -> Unit = {},
    startOnOpen: Boolean = false,
    topic: String? = null,
    suggestionId: String? = null,
    viewModel: ConversationViewModel = hiltViewModel(),
    feedback: FeedbackViewModel = hiltViewModel(),
) {
    // The session's own tutor name (from POST /sessions) wins over the profile's while it runs.
    val sessionName by remember { viewModel.state.map { it.tutorName }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = null)
    CompositionLocalProvider(LocalTutorName provides (sessionName ?: LocalTutorName.current)) {
        ConversationBody(onOpenSettings, onHome, onOpenProgress, startOnOpen, topic, suggestionId, viewModel, feedback)
    }
}

/** What the body's buttons do, kept apart so the screen's own function stays short. */
private class PhaseActions(
    val onChooseTopic: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onHome: () -> Unit,
)

@Composable
private fun PhaseBody(
    state: ConversationUiState,
    feedback: FeedbackViewModel,
    actions: PhaseActions,
) {
    when (state.phase) {
        Phase.Idle -> StartPanel(state.isConfigured, actions.onChooseTopic, actions.onOpenSettings)
        // The session itself is the conversation list, laid out by the screen: it scrolls on its own.
        Phase.Starting, Phase.Active, Phase.Ending -> Unit
        Phase.Ended ->
            state.summary?.let {
                SummaryPanel(
                    summary = it,
                    topic = state.topic,
                    sessionId = state.summarySessionId,
                    feedback = feedback,
                    onNewSession = {
                        feedback.onLeave()
                        actions.onChooseTopic()
                    },
                    onHome = {
                        feedback.onLeave()
                        actions.onHome()
                    },
                )
            }
    }
}

@Composable
private fun ConversationBody(
    onOpenSettings: () -> Unit,
    onHome: () -> Unit,
    onOpenProgress: () -> Unit,
    startOnOpen: Boolean,
    topic: String?,
    suggestionId: String?,
    viewModel: ConversationViewModel,
    feedback: FeedbackViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val level = viewModel.micLevel.collectAsStateWithLifecycle()
    // Coming from Home's "Start session" button: no second tap needed once the server is set up.
    StartOnOpen(startOnOpen && state.isConfigured) { viewModel.startSession(topic, suggestionId) }
    var choosingTopic by remember { mutableStateOf(false) }
    var changingTopic by remember { mutableStateOf(false) }
    var showingPlan by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var hasMic by remember { mutableStateOf(context.hasMicPermission()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hasMic = context.hasMicPermission() }
    // Leaving the app never leaves the microphone on.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onAppStopped() }
    val askForMic =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasMic = granted
            viewModel.onMicPermissionResult(granted)
        }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        val inSession = state.phase == Phase.Active || state.phase == Phase.Starting || state.phase == Phase.Ending
        val endStuck = rememberEndStuck(state)
        // One tap asks to end; the session really ends after a 5 s "Undo" window.
        val pendingEnd =
            rememberPendingEnd { if (state.isSending) viewModel.cancelTurnAndEnd() else viewModel.endSession() }
        UndoOnTalk(state, pendingEnd)
        GoodbyeEffect(state, pendingEnd)
        PracticeTopBar(
            state = state,
            onOpenSettings = onOpenSettings,
            endButton = {
                if (inSession) {
                    EndSessionButton(
                        enabled = endEnabled(state, endStuck) && pendingEnd.reason == null,
                        onClick = { pendingEnd.start(EndReason.Asked) },
                        modifier = Modifier.padding(end = Spacing.s),
                    )
                }
            },
        )
        if (inSession) {
            Column(modifier = Modifier.padding(horizontal = Spacing.page)) {
                EndBar(state, endStuck, pendingEnd, viewModel::keepPractising)
            }
        }
        // Pinned under the top bar, so an error or notice stays visible at large text.
        Column(modifier = Modifier.padding(horizontal = Spacing.page)) {
            Banners(
                state = state,
                context = context,
                onRetry = viewModel::retry,
                onDismissError = viewModel::dismissError,
                onDismissNotice = viewModel::dismissNotice,
                onOpenSettings = onOpenSettings,
            )
        }
        if (inSession) {
            SessionBody(
                state = state,
                viewModel = viewModel,
                onChangeTopic = { changingTopic = true },
                onChip = { chip -> useChip(chip, viewModel, onOpenProgress) { showingPlan = true } },
                modifier = Modifier.weight(1f),
            )
        } else {
            // The start and summary screens scroll as one page between the top bar and the screen's end.
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        // No talk button here, so the body keeps clear of the navigation bar itself.
                        .navigationBarsPadding()
                        .padding(start = Spacing.page, end = Spacing.page, bottom = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                PhaseBody(
                    state = state,
                    feedback = feedback,
                    actions =
                        PhaseActions(
                            onChooseTopic = { choosingTopic = true },
                            onOpenSettings = onOpenSettings,
                            onHome = onHome,
                        ),
                )
            }
        }
        if (inSession) {
            OrbZone(
                state = state,
                level = level,
                hasMic = hasMic,
                onAskForMic = { askForMic.launch(Manifest.permission.RECORD_AUDIO) },
                onPress = viewModel::onTalkPressed,
                onTapStart = viewModel::onTapModeStarted,
                onRelease = viewModel::onTalkReleased,
                onCancel = viewModel::onTalkCancelled,
            )
        }
    }
    if (changingTopic) {
        TopicSheet(
            title = stringResource(R.string.topic_sheet_change),
            ownOnly = true,
            onChosen = { chosen ->
                changingTopic = false
                chosen?.let(viewModel::changeTopic)
            },
            onDismiss = { changingTopic = false },
        )
    }
    PlanSheetWhen(showingPlan) { showingPlan = false }
    if (choosingTopic) {
        TopicSheet(
            title = stringResource(R.string.topic_sheet_title),
            onChosen = { chosen ->
                choosingTopic = false
                viewModel.startSession(chosen)
            },
            onDismiss = { choosingTopic = false },
        )
    }
}

/**
 * During a session: the topic line stays at the top, then the conversation, which is the only part that scrolls.
 * The timer in the top bar and the talk button below stay put.
 */
@Composable
private fun SessionBody(
    state: ConversationUiState,
    viewModel: ConversationViewModel,
    onChangeTopic: () -> Unit,
    onChip: (ActionChip) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (state.phase == Phase.Active) {
            Column(modifier = Modifier.padding(horizontal = Spacing.page, vertical = Spacing.s)) {
                TopicBar(state, TopicActions(onAnother = onChangeTopic, onRetry = viewModel::changeTopic))
            }
        }
        state.actionChip?.let { chip -> ActionChipRow(chip, onClick = { onChip(chip) }) }
        ConversationList(state, onReplay = viewModel::replay, modifier = Modifier.weight(1f))
    }
}

/** The learner tapped Lily's shortcut: Progress opens the Progress tab, Plan opens the plan card. */
private fun useChip(
    chip: ActionChip,
    viewModel: ConversationViewModel,
    onOpenProgress: () -> Unit,
    onShowPlan: () -> Unit,
) {
    viewModel.clearActionChip()
    when (chip) {
        ActionChip.Progress -> onOpenProgress()
        ActionChip.Plan -> onShowPlan()
    }
}

@Composable
private fun PlanSheetWhen(
    show: Boolean,
    onDismiss: () -> Unit,
) {
    if (show) PlanSheet(onDismiss = onDismiss)
}

@Composable
private fun StartOnOpen(
    start: Boolean,
    onStart: () -> Unit,
) {
    LaunchedEffect(start) { if (start) onStart() }
}

@Composable
private fun Banners(
    state: ConversationUiState,
    context: Context,
    onRetry: () -> Unit,
    onDismissError: () -> Unit,
    onDismissNotice: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    state.error?.let { error ->
        ErrorCard(
            error = error,
            canRetry = state.retryAction != null,
            onRetry = onRetry,
            onDismiss = onDismissError,
            onOpenSettings = onOpenSettings,
        )
    }
    state.notice?.let { notice -> NoticeCard(notice = notice, onDismiss = onDismissNotice, context = context) }
}

@Composable
private fun StartPanel(
    configured: Boolean,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Text(
            stringResource(if (configured) R.string.start_hint else R.string.not_configured),
            style = MaterialTheme.typography.headlineSmall,
        )
        PrimaryButton(
            text = stringResource(if (configured) R.string.start_session else R.string.open_settings),
            onClick = if (configured) onStart else onOpenSettings,
        )
    }
}

@Composable
private fun ErrorCard(
    error: TutorError,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(errorText(error))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canRetry) TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                if (error == TutorError.Unauthorized || error == TutorError.NotConfigured) {
                    TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.open_settings)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
            }
        }
    }
}

@Composable
private fun NoticeCard(
    notice: Notice,
    onDismiss: () -> Unit,
    context: Context,
) {
    Card {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(
                    when (notice) {
                        Notice.TooShort -> R.string.notice_too_short
                        Notice.MicPermissionDenied -> R.string.notice_mic_denied
                        Notice.MicUnavailable -> R.string.notice_mic_unavailable
                        Notice.Cancelled -> R.string.notice_cancelled
                    },
                ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (notice == Notice.MicPermissionDenied) {
                    TextButton(onClick = { context.openAppSettings() }) {
                        Text(stringResource(R.string.open_system_settings))
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
            }
        }
    }
}

@Composable
private fun errorText(error: TutorError): String =
    when (error) {
        is TutorError.Server -> stringResource(R.string.error_server, error.code)
        else -> stringResource(errorRes(error))
    }

private fun errorRes(error: TutorError): Int =
    when (error) {
        TutorError.NotConfigured -> R.string.error_not_configured
        TutorError.Unauthorized -> R.string.error_unauthorized
        TutorError.ConsentRequired -> R.string.error_consent_required
        TutorError.Timeout -> R.string.error_timeout
        TutorError.Network -> R.string.error_network
        TutorError.SessionGone -> R.string.error_session_gone
        TutorError.RecordingTooLong -> R.string.error_too_long
        TutorError.InvalidAudio -> R.string.error_invalid_audio
        is TutorError.NoSpeech -> R.string.error_no_speech
        else -> stageErrorRes(error)
    }

/** The failures the server names with a `code`, by the stage that failed. */
private fun stageErrorRes(error: TutorError): Int =
    when (error) {
        TutorError.AudioUnreadable -> R.string.error_audio_unreadable
        TutorError.SpeechRecognitionFailed -> R.string.error_stt_failed
        TutorError.TutorTimeout -> R.string.error_tutor_timeout
        TutorError.TutorUnreachable -> R.string.error_tutor_unreachable
        TutorError.TutorDeclined -> R.string.error_tutor_declined
        TutorError.TutorBusy -> R.string.error_tutor_busy
        TutorError.ServerMisconfigured -> R.string.error_server_misconfigured
        else -> R.string.error_unavailable
    }

private fun Context.hasMicPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
