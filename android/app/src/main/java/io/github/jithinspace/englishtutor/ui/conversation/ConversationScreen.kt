package io.github.jithinspace.englishtutor.ui.conversation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.ui.theme.LearnerBubbleShape
import io.github.jithinspace.englishtutor.ui.theme.LearnerTextStyle
import io.github.jithinspace.englishtutor.ui.theme.TutorBubbleShape
import io.github.jithinspace.englishtutor.ui.theme.TutorTextStyle
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    onOpenSettings: () -> Unit,
    startOnOpen: Boolean = false,
    viewModel: ConversationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Coming from Home's "Start session" button: no second tap needed once the server is set up.
    LaunchedEffect(startOnOpen, state.isConfigured) {
        if (startOnOpen && state.isConfigured) viewModel.startSession()
    }
    val context = LocalContext.current
    var hasMic by remember { mutableStateOf(context.hasMicPermission()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hasMic = context.hasMicPermission() }
    val askForMic =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasMic = granted
            viewModel.onMicPermissionResult(granted)
        }

    var confirmEnd by remember { mutableStateOf(false) }
    if (confirmEnd) {
        EndSessionDialog(
            onConfirm = {
                confirmEnd = false
                viewModel.endSession()
            },
            onDismiss = { confirmEnd = false },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (state.phase == Phase.Active) {
                        TextButton(onClick = { confirmEnd = true }, enabled = state.canTalk && !state.isRecording) {
                            Text(stringResource(R.string.end_session))
                        }
                    }
                    TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.settings_title)) }
                },
            )
        },
        bottomBar = {
            if (state.phase == Phase.Active) {
                TalkBar(
                    state = state,
                    hasMic = hasMic,
                    onAskForMic = { askForMic.launch(Manifest.permission.RECORD_AUDIO) },
                    onPress = viewModel::onTalkPressed,
                    onRelease = viewModel::onTalkReleased,
                )
            }
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.error?.let { error ->
                ErrorCard(
                    error = error,
                    canRetry = state.retryAction != null,
                    onRetry = viewModel::retry,
                    onDismiss = viewModel::dismissError,
                    onOpenSettings = onOpenSettings,
                )
            }
            state.notice?.let { notice ->
                NoticeCard(notice = notice, onDismiss = viewModel::dismissNotice, context = context)
            }
            when (state.phase) {
                Phase.Idle, Phase.Starting ->
                    StartPanel(
                        configured = state.isConfigured,
                        starting = state.phase == Phase.Starting,
                        onStart = viewModel::startSession,
                        onOpenSettings = onOpenSettings,
                    )
                Phase.Active, Phase.Ending ->
                    Conversation(
                        state = state,
                        onReplay = viewModel::replay,
                        modifier = Modifier.weight(1f),
                    )
                Phase.Ended -> state.summary?.let { SummaryPanel(it, onNewSession = viewModel::startSession) }
            }
        }
    }
}

@Composable
private fun StartPanel(
    configured: Boolean,
    starting: Boolean,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!configured) {
            Text(stringResource(R.string.not_configured))
            Button(onClick = onOpenSettings) { Text(stringResource(R.string.open_settings)) }
        } else if (starting) {
            CircularProgressIndicator()
        } else {
            Text(stringResource(R.string.start_hint))
            Button(onClick = onStart) { Text(stringResource(R.string.start_session)) }
        }
    }
}

@Composable
private fun Conversation(
    state: ConversationUiState,
    onReplay: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(state.messages, key = { it.id }) { message ->
            when (message) {
                is ChatMessage.Tutor ->
                    TutorBubble(
                        message = message,
                        playing = state.playingMessageId == message.id,
                        onReplay = { onReplay(message.id) },
                    )
                is ChatMessage.Learner -> LearnerBubble(message)
            }
        }
        if (state.isSending || state.phase == Phase.Ending) {
            item { CircularProgressIndicator(modifier = Modifier.padding(8.dp)) }
        }
    }
}

@Composable
private fun TutorBubble(
    message: ChatMessage.Tutor,
    playing: Boolean,
    onReplay: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(fraction = 0.9f),
        shape = TutorBubbleShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(stringResource(R.string.tutor_label), style = MaterialTheme.typography.labelLarge)
            Text(message.text, style = TutorTextStyle)
            if (message.audio != null) {
                TextButton(onClick = onReplay, enabled = !playing) {
                    Text(stringResource(if (playing) R.string.playing else R.string.replay))
                }
            }
        }
    }
}

@Composable
private fun LearnerBubble(message: ChatMessage.Learner) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(fraction = 0.9f),
            shape = LearnerBubbleShape,
            colors =
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(stringResource(R.string.you_label), style = MaterialTheme.typography.labelLarge)
                Text(message.transcript, style = LearnerTextStyle)
            }
        }
        if (message.corrections.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(fraction = 0.9f),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.corrections_label), style = MaterialTheme.typography.labelLarge)
                    message.corrections.forEach { correction ->
                        Column {
                            Text(stringResource(R.string.correction_line, correction.original, correction.corrected))
                            Text(correction.explanation, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TalkBar(
    state: ConversationUiState,
    hasMic: Boolean,
    onAskForMic: () -> Unit,
    onPress: () -> Unit,
    onRelease: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(
            // The app draws edge to edge, and Scaffold does not pad its bottom bar for system bars.
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DockContent(state, hasMic, onAskForMic, onPress, onRelease)
        }
    }
}

@Composable
private fun DockContent(
    state: ConversationUiState,
    hasMic: Boolean,
    onAskForMic: () -> Unit,
    onPress: () -> Unit,
    onRelease: () -> Unit,
) {
    if (hasMic) {
        HoldToTalkButton(
            enabled = state.canTalk,
            recording = state.isRecording,
            onPress = onPress,
            onRelease = onRelease,
        )
    } else {
        Text(stringResource(R.string.mic_rationale))
        Button(onClick = onAskForMic) { Text(stringResource(R.string.mic_allow)) }
    }
}

@Composable
private fun EndSessionDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.end_session_title)) },
        text = { Text(stringResource(R.string.end_session_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.end_session)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.keep_practising)) } },
    )
}

@Composable
private fun HoldToTalkButton(
    enabled: Boolean,
    recording: Boolean,
    onPress: () -> Unit,
    onRelease: () -> Unit,
) {
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val gestures =
        if (enabled) {
            Modifier.pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        currentOnPress()
                        try {
                            tryAwaitRelease()
                        } finally {
                            // Also runs if the gesture is cancelled, so the microphone never stays on.
                            currentOnRelease()
                        }
                    },
                )
            }
        } else {
            Modifier
        }
    val tutorColors = TutorTheme.colors
    val color =
        when {
            !enabled -> tutorColors.disabled
            recording -> tutorColors.recording
            else -> tutorColors.micFill
        }
    val labelColor =
        when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
            recording -> MaterialTheme.colorScheme.background
            else -> tutorColors.onMicFill
        }
    Surface(shape = CircleShape, color = color, modifier = Modifier.size(120.dp).then(gestures)) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(if (recording) R.string.release_to_send else R.string.hold_to_talk),
                color = labelColor,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Composable
private fun SummaryPanel(
    summary: SessionSummary,
    onNewSession: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.summary_title), style = MaterialTheme.typography.titleLarge)
        Text(summary.summary)
        SummarySection(stringResource(R.string.summary_strengths), summary.strengths)
        SummarySection(
            stringResource(R.string.summary_errors),
            summary.errors.map { stringResource(R.string.summary_error_line, it.example, it.fix) },
        )
        SummarySection(stringResource(R.string.summary_focus), summary.focusNext)
        Button(onClick = onNewSession) { Text(stringResource(R.string.start_session)) }
    }
}

@Composable
private fun SummarySection(
    title: String,
    lines: List<String>,
) {
    if (lines.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontWeight = FontWeight.Bold)
        lines.forEach { Text("• $it") }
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
        TutorError.NotConfigured -> stringResource(R.string.error_not_configured)
        TutorError.Unauthorized -> stringResource(R.string.error_unauthorized)
        TutorError.Timeout -> stringResource(R.string.error_timeout)
        TutorError.Network -> stringResource(R.string.error_network)
        TutorError.SessionGone -> stringResource(R.string.error_session_gone)
        TutorError.RecordingTooLong -> stringResource(R.string.error_too_long)
        TutorError.InvalidAudio -> stringResource(R.string.error_invalid_audio)
        is TutorError.NoSpeech -> stringResource(R.string.error_no_speech)
        is TutorError.Unavailable -> stringResource(R.string.error_unavailable)
        is TutorError.Server -> stringResource(R.string.error_server, error.code)
    }

private fun Context.hasMicPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
