package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import kotlinx.coroutines.delay

/** After this long without a reply, "End session" becomes "Cancel and end". */
private const val STUCK_AFTER_MILLIS = 20_000L

/** How long the learner can take back "End session". */
internal const val END_UNDO_MILLIS = 5_000L

private val StopSquare = 14.dp

/** Why the session is about to end by itself: Lily said goodbye (End session asks a question instead). */
internal enum class EndReason { Goodbye, }

/**
 * One short wait before a session ends by itself after Lily's goodbye, with a way to take it back, because a wrong
 * goodbye flag must never end a session the learner wants to go on with.
 */
@Stable
internal class PendingEnd {
    var reason by mutableStateOf<EndReason?>(null)
        private set

    fun start(why: EndReason) {
        reason = why
    }

    fun undo() {
        reason = null
    }
}

/** Runs [onEnd] once [END_UNDO_MILLIS] after [PendingEnd.start], unless it is undone first. */
@Composable
internal fun rememberPendingEnd(onEnd: () -> Unit): PendingEnd {
    val pending = remember { PendingEnd() }
    val latest by rememberUpdatedState(onEnd)
    LaunchedEffect(pending.reason) {
        if (pending.reason != null) {
            delay(END_UNDO_MILLIS)
            pending.undo()
            latest()
        }
    }
    return pending
}

/**
 * True once a reply has been awaited for 20 s. Derived from when the wait began (kept in the view model), so turning
 * the phone does not restart the 20 s.
 */
@Composable
internal fun rememberEndStuck(state: ConversationUiState): Boolean {
    val since = state.sendingSinceMillis
    var stuck by remember(since) { mutableStateOf(since != null && monotonicMillis() - since >= STUCK_AFTER_MILLIS) }
    LaunchedEffect(since) {
        if (since != null && !stuck) {
            delay(maxOf(0L, STUCK_AFTER_MILLIS - (monotonicMillis() - since)))
            stuck = true
        }
    }
    return stuck
}

/** True when "End session" can be pressed: never while recording, and not while a reply is still arriving. */
internal fun endEnabled(
    state: ConversationUiState,
    stuck: Boolean,
): Boolean = state.phase == Phase.Active && !state.isRecording && !(state.isSending && !stuck)

/**
 * The "End session" button in the top bar: a clear pill with a stop square, strong contrast, one tap. It only asks
 * to end; the screen shows a 5 s "Undo" before the session really ends.
 */
@Composable
internal fun EndSessionButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val edge = if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        border = BorderStroke(1.5.dp, edge),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        modifier = modifier.heightIn(min = 52.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(
                Modifier
                    .size(StopSquare)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                    .clearAndSetSemantics {},
            ) {}
            Text(stringResource(R.string.end_session), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/** A line under the top bar while the tutor is replying: why "End session" waits, or that it can cancel and end. */
@Composable
internal fun EndSessionCaption(
    state: ConversationUiState,
    stuck: Boolean,
) {
    val caption =
        when {
            state.isSending && !stuck -> stringResource(R.string.end_session_wait, tutorName())
            state.isSending -> stringResource(R.string.end_session_cancel_and_end)
            else -> null
        }
    caption?.let { Text(it, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** One question when the learner taps End session (#293): nothing ends before the answer, and there is no Undo. */
@Composable
internal fun EndQuestion(
    onEnd: () -> Unit,
    onKeepTalking: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepTalking,
        title = { Text(stringResource(R.string.end_question_title)) },
        confirmButton = {
            TextButton(onClick = onEnd, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.end_question_end), fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepTalking, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.end_question_keep), fontWeight = FontWeight.ExtraBold)
            }
        },
    )
}

/**
 * Shows "End this session?" once the returned function is called, after running [onAsk] (Lily stops at once; nothing
 * ends before the answer). [onEnd] runs on "End and see summary".
 */
@Composable
internal fun rememberEndAsk(
    onEnd: () -> Unit,
    onAsk: () -> Unit,
): () -> Unit {
    var asking by remember { mutableStateOf(false) }
    if (asking) {
        EndQuestion(
            onEnd = {
                asking = false
                onEnd()
            },
            onKeepTalking = { asking = false },
        )
    }
    return {
        onAsk()
        asking = true
    }
}

/** "Lily is saying goodbye" with Keep practising and End now, shown for [END_UNDO_MILLIS] after her goodbye. */
@Composable
internal fun EndUndoBar(
    onUndo: () -> Unit,
    onEndNow: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val modifier =
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { liveRegion = LiveRegionMode.Polite }
    val message = stringResource(R.string.end_session_goodbye, tutorName())
    val undoLabel = stringResource(R.string.keep_practising)
    // Two lines at every size: the words on top, the buttons under them on the right.
    Column(modifier = modifier.padding(start = Spacing.m)) {
        UndoMessage(message, Modifier.padding(top = Spacing.s, end = Spacing.m))
        Row(modifier = Modifier.align(Alignment.End).padding(end = Spacing.s)) {
            UndoButtons(undoLabel, onUndo, onEndNow)
        }
    }
}

@Composable
private fun UndoMessage(
    text: String,
    modifier: Modifier,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

@Composable
private fun UndoButtons(
    undoLabel: String,
    onUndo: () -> Unit,
    onEndNow: () -> Unit,
) {
    TextButton(onClick = onEndNow, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(
            stringResource(R.string.end_session_now),
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(undoLabel, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
    }
}

/** Pressing the talk button while "Undo" is showing counts as Undo: the learner is going on, not leaving. */
@Composable
internal fun UndoOnTalk(
    state: ConversationUiState,
    pendingEnd: PendingEnd,
) {
    LaunchedEffect(state.isRecording) {
        if (state.isRecording) pendingEnd.undo()
    }
}

/** Lily said goodbye and the sound is over: ask the same 5 s "Keep practising" as for End session. */
@Composable
internal fun GoodbyeEffect(
    state: ConversationUiState,
    pendingEnd: PendingEnd,
) {
    LaunchedEffect(state.goodbyeHeard) {
        // When the time ran out the time-is-up card asks instead (#188).
        if (state.goodbyeHeard && !state.timeUp && pendingEnd.reason == null) pendingEnd.start(EndReason.Goodbye)
    }
}

/** The line under the top bar: the undo bar while an end is pending, else why End session waits. */
@Composable
internal fun EndBar(
    state: ConversationUiState,
    stuck: Boolean,
    pendingEnd: PendingEnd,
    onKeepPractising: () -> Unit,
    onEndNow: () -> Unit,
    onRetrySummary: () -> Unit,
) {
    val reason = pendingEnd.reason
    when {
        reason != null ->
            EndUndoBar(
                onUndo = {
                    pendingEnd.undo()
                    onKeepPractising()
                },
                onEndNow = {
                    pendingEnd.undo()
                    onEndNow()
                },
            )
        state.phase == Phase.Ending -> PreparingSummary(state, onRetrySummary)
        else -> EndSessionCaption(state, stuck)
    }
}

/** Shown from the moment the session really ends until the summary arrives, so the screen never looks stuck. */
@Composable
internal fun PreparingSummary(
    state: ConversationUiState,
    onRetry: () -> Unit,
) {
    val message =
        when {
            state.summaryFailed -> stringResource(R.string.end_session_failed)
            state.summarySlow -> stringResource(R.string.end_session_slow)
            else -> stringResource(R.string.end_session_preparing, tutorName())
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(Spacing.m)
                .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        if (!state.summaryFailed) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (state.summaryFailed) {
            EdgeTextButton(onClick = onRetry, atRight = true) {
                Text(
                    stringResource(R.string.end_session_try_again),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
