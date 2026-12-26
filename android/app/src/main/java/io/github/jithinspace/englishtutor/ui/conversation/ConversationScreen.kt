package io.github.jithinspace.englishtutor.ui.conversation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import io.github.jithinspace.englishtutor.ui.settings.DisplayPrefsViewModel
import io.github.jithinspace.englishtutor.ui.theme.LocalTutorName
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion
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
    continueSessionId: String? = null,
    viewModel: ConversationViewModel = hiltViewModel(),
    feedback: FeedbackViewModel = hiltViewModel(),
) {
    // The session's own tutor name (from POST /sessions) wins over the profile's while it runs.
    val sessionName by remember { viewModel.state.map { it.tutorName }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = null)
    val ending by remember { viewModel.state.map { it.phase == Phase.Ending }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = false)
    CompositionLocalProvider(LocalTutorName provides (sessionName ?: LocalTutorName.current)) {
        Box {
            // Under the preparing page the talk stays composed (its state is kept) but is hidden from TalkBack.
            Box(modifier = if (ending) Modifier.clearAndSetSemantics {} else Modifier) {
                ConversationBody(
                    onOpenSettings,
                    onHome,
                    onOpenProgress,
                    startOnOpen,
                    StartIntent(topic, suggestionId, continueSessionId),
                    viewModel,
                    feedback,
                )
            }
            if (ending) PreparingPage(viewModel, onHome)
        }
    }
}

/** What the session on this page starts from: a topic, a suggestion or an earlier conversation. */
private class StartIntent(
    val topic: String?,
    val suggestionId: String?,
    val continueSessionId: String?,
)

/** The time-is-up card (#188) in place of the talk button once the time ran out; the talk button otherwise. */
@Composable
private fun TimeUpOr(
    state: ConversationUiState,
    viewModel: ConversationViewModel,
    talkButton: @Composable () -> Unit,
) {
    if (state.timeUpShown) {
        TimeUpCard(
            extended = state.extraMinutes > 0,
            onKeepGoing = viewModel::extendSession,
            onFinish = viewModel::endSession,
        )
    } else {
        talkButton()
    }
}

/** What the body's buttons do, kept apart so the screen's own function stays short. */
private class PhaseActions(
    val onChooseTopic: () -> Unit,
    val onChangeTopic: () -> Unit,
    val onShowEarlier: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onHome: () -> Unit,
)

/** The top bar and the "ending" bar under it. */
@Composable
private fun SessionTop(
    state: ConversationUiState,
    endStuck: Boolean,
    pendingEnd: PendingEnd,
    onAskEnd: () -> Unit,
    onCancelStart: () -> Unit,
    onKeepPractising: () -> Unit,
    onEndNow: () -> Unit,
) {
    PracticeTopBar(
        state = state,
        endButton = {
            TopRightButton(
                state = state,
                endEnabled = endEnabled(state, endStuck) && pendingEnd.reason == null,
                onEnd = onAskEnd,
                onCancelStart = onCancelStart,
            )
        },
    )
    Column(modifier = Modifier.padding(horizontal = Spacing.page)) {
        EndBar(state, endStuck, pendingEnd, onKeepPractising, onEndNow)
    }
}

/** Cancel while a session starts (nothing has begun yet), End session afterwards. */
@Composable
private fun TopRightButton(
    state: ConversationUiState,
    endEnabled: Boolean,
    onEnd: () -> Unit,
    onCancelStart: () -> Unit,
) {
    if (state.phase == Phase.Starting) {
        CancelStartButton(onClick = onCancelStart, modifier = Modifier.padding(end = Spacing.s))
    } else {
        EndSessionButton(enabled = endEnabled, onClick = onEnd, modifier = Modifier.padding(end = Spacing.s))
    }
}

@Composable
private fun PhaseBody(
    state: ConversationUiState,
    viewModel: ConversationViewModel,
    feedback: FeedbackViewModel,
    actions: PhaseActions,
    spoken: SpokenNow,
    listenFirst: Boolean,
) {
    when (state.phase) {
        Phase.Idle -> StartPanel(state.isConfigured, actions.onChooseTopic, actions.onOpenSettings)
        Phase.Starting, Phase.Active, Phase.Ending ->
            PracticeBody(
                state = state,
                onReplay = viewModel::replay,
                topicActions = TopicActions(onAnother = actions.onChangeTopic, onRetry = viewModel::changeTopic),
                onShowEarlier = actions.onShowEarlier,
                onTryAgainStart = viewModel::retryStart,
                replyPosition = viewModel.replyPosition.collectAsStateWithLifecycle(),
                listenFirst = listenFirst,
            )
        Phase.Ended ->
            state.summary?.let {
                SummaryPanel(
                    summary = it,
                    minutes = sessionMinutes(state.frozenElapsedMillis),
                    elapsedMillis = state.frozenElapsedMillis,
                    words = state.learnerWords?.takeIf { it > 0 },
                    sessionId = state.summarySessionId,
                    feedback = feedback,
                    spoken = spoken,
                    tip =
                        TipActions(
                            answer = state.tipAnswer,
                            problem = state.tipProblem,
                            onNotForMe = viewModel::dismissTip,
                            onPractise = viewModel::practiseTip,
                        ),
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
    intent: StartIntent,
    viewModel: ConversationViewModel,
    feedback: FeedbackViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val level = viewModel.micLevel.collectAsStateWithLifecycle()
    val talkMode by hiltViewModel<DisplayPrefsViewModel>().talkMode.collectAsStateWithLifecycle()
    val listenFirst = rememberListenFirst()
    // Coming from Home's "Start session" button: no second tap needed once the server is set up.
    StartOnOpen(startOnOpen && state.isConfigured) {
        viewModel.startSession(intent.topic, intent.suggestionId, intent.continueSessionId)
    }
    var choosingTopic by remember { mutableStateOf(false) }
    var changingTopic by remember { mutableStateOf(false) }
    var showingEarlier by remember { mutableStateOf(false) }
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
        // One tap asks "End this session?"; only the answer ends it.
        val endNow = { if (state.isSending) viewModel.cancelTurnAndEnd() else viewModel.endSession() }
        val pendingEnd = rememberPendingEnd(endNow)
        val askEnd =
            rememberEndAsk(
                state = state,
                onEnd = endNow,
                onLeaveEmpty = {
                    viewModel.leaveEmpty()
                    onHome()
                },
                onAsk = viewModel::stopSpeaking,
            )
        UndoOnTalk(state, pendingEnd)
        GoodbyeEffect(state, pendingEnd)
        if (inSession) {
            SessionTop(
                state = state,
                endStuck = endStuck,
                pendingEnd = pendingEnd,
                onAskEnd = askEnd,
                onCancelStart = { if (viewModel.cancelStart()) onHome() },
                onKeepPractising = viewModel::keepPractising,
                onEndNow = endNow,
            )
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
        val summaryShown = state.phase == Phase.Ended && state.summary != null
        val spoken = rememberSpokenSummary(state.summary.takeIf { summaryShown }, state.summarySessionId)
        if (inSession) {
            LilyStrip(
                speaking = state.tutorHeard,
                level = viewModel.replyLevel.collectAsStateWithLifecycle(),
                saying = state.saying,
                position = viewModel.replyPosition.collectAsStateWithLifecycle(),
            )
            LilyShortcut(state.actionChip, viewModel, onOpenProgress)
        }
        ConversationScroll(inSession = inSession, padNav = !summaryShown, modifier = Modifier.weight(1f)) {
            PhaseBody(
                state = state,
                viewModel = viewModel,
                feedback = feedback,
                spoken = spoken,
                listenFirst = listenFirst,
                actions =
                    PhaseActions(
                        onChooseTopic = { choosingTopic = true },
                        onChangeTopic = { changingTopic = true },
                        onShowEarlier = { showingEarlier = true },
                        onOpenSettings = onOpenSettings,
                        onHome = onHome,
                    ),
            )
        }
        if (summaryShown) {
            SummaryButtons(
                practise = state.summary?.let(::firstFocusTitle),
                lit = spoken.action,
                onPractise = {
                    feedback.onLeave()
                    viewModel.startSession(it)
                },
                onTalkAgain = {
                    feedback.onLeave()
                    choosingTopic = true
                },
                onHome = {
                    feedback.onLeave()
                    onHome()
                },
            )
        }
        if (inSession) {
            TimeUpOr(state, viewModel) {
                OrbZone(
                    state = state,
                    level = level,
                    hasMic = hasMic,
                    talkMode = talkMode,
                    onAskForMic = { askForMic.launch(Manifest.permission.RECORD_AUDIO) },
                    onPress = viewModel::onTalkPressed,
                    onTapStart = viewModel::onTapModeStarted,
                    onRelease = viewModel::onTalkReleased,
                    onCancel = viewModel::onTalkCancelled,
                )
            }
        }
    }
    if (showingEarlier) EarlierSheet(state.messages, onDismiss = { showingEarlier = false })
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
 * What Lily offered to show after her last reply: one chip the learner may tap. "Show my progress" opens the Progress
 * tab, "See my plan" opens the plan card. Nothing opens until the tap.
 */
@Composable
private fun LilyShortcut(
    chip: ActionChip?,
    viewModel: ConversationViewModel,
    onOpenProgress: () -> Unit,
) {
    var showingPlan by remember { mutableStateOf(false) }
    chip?.let {
        ActionChipRow(
            chip = it,
            onClick = {
                viewModel.clearActionChip()
                if (it == ActionChip.Progress) onOpenProgress() else showingPlan = true
            },
        )
    }
    if (showingPlan) PlanSheet(onDismiss = { showingPlan = false })
}

/** In a session the newest line is at the bottom; the Summary (and the start page) always open at the top. */
internal fun scrollTarget(
    inSession: Boolean,
    maxValue: Int,
): Int = if (inSession) maxValue else 0

/**
 * The body scrolls between the fixed top bar and the fixed orb zone (200% text). It starts at the top under the face;
 * in a session, once the text is taller than the area, it follows the newest line down to the talk button.
 */
@Composable
private fun ConversationScroll(
    inSession: Boolean,
    padNav: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    var viewportTop by remember { mutableFloatStateOf(0f) }
    var viewportHeight by remember { mutableIntStateOf(0) }
    // Outside the scroll, so the text ends above the navigation bar instead of running under it (Summary).
    BoxWithConstraints(
        modifier =
            modifier
                .onGloballyPositioned {
                    viewportTop = it.positionInRoot().y
                    viewportHeight = it.size.height
                }.fillMaxWidth()
                .then(
                    if (inSession ||
                        !padNav
                    ) {
                        Modifier
                    } else {
                        Modifier.navigationBarsPadding()
                    },
                ),
    ) {
        val scroll = rememberScrollState()
        // A touch or a scroll by hand never stops Lily (Jithin: only the sound button, leaving the page or starting a
        // practice does); she scrolls the page herself to the part she is talking about.
        // The newest line at the bottom in a session; the Summary and the start page open at the top and stay where
        // the learner or Lily scrolled them when their content grows ("See details").
        LaunchedEffect(scroll.maxValue, inSession) { if (inSession) scroll.scrollTo(scroll.maxValue) }
        LaunchedEffect(inSession) { if (!inSession) scroll.scrollTo(0) }
        val reduceMotion by rememberUpdatedState(rememberReduceMotion())
        val follow =
            remember(scroll) { PageFollow(scroll, { viewportTop }, { viewportHeight }, { reduceMotion }) }
        LaunchedEffect(follow) {
            scroll.interactionSource.interactions.collect { if (it is DragInteraction) follow.handScrolled() }
        }
        val spacing = Spacing.m
        CompositionLocalProvider(LocalPageFollow provides follow) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(scroll)
                        .heightIn(min = maxHeight)
                        .padding(start = Spacing.page, end = Spacing.page, bottom = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = content,
            )
        }
    }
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
                        Notice.TooLong -> R.string.notice_too_long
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
