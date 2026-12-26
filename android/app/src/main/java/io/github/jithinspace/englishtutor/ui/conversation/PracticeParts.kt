package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Correction
import io.github.jithinspace.englishtutor.data.settings.TalkMode
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.OrbState
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.TalkButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.components.talkLabel
import io.github.jithinspace.englishtutor.ui.theme.GettingReadyStyle
import io.github.jithinspace.englishtutor.ui.theme.LearnerWordsStyle
import io.github.jithinspace.englishtutor.ui.theme.NoteShape
import io.github.jithinspace.englishtutor.ui.theme.ReplyLeadStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorQuestionStyle
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import kotlinx.coroutines.delay

/** Above this system font scale, "Earlier in this session" moves into the overflow menu (token sheet). */
private const val ORB_ZONE_MIN_DP = 200
private const val MAX_TAP_MILLIS = 60_000L
private const val BIN_SLOT_DP = 48
private const val BIN_DP = 48
private const val BIN_GAP_DP = 44
private const val TALK_ROW_DP = 72
private const val BIN_LABEL_OFFSET_DP = 36
private const val THINKING_ALPHA = 0.55f

@Composable
internal fun PracticeTopBar(
    state: ConversationUiState,
    endButton: @Composable () -> Unit,
) {
    // Timer on the left, End session on the right. Settings is not reachable inside a session: the way out is End.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = Spacing.page, end = 16.dp),
    ) {
        SessionTimer(state)
        // The tutor's name stays as the screen heading for TalkBack, but takes no room.
        val name = tutorName()
        Spacer(
            Modifier.weight(1f).semantics {
                heading()
                contentDescription = name
            },
        )
        endButton()
    }
    // A thin line, so text scrolled under the bar is cut at an edge.
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** The exchange in focus, then (at normal text size) the earlier ones. */
@Composable
internal fun PracticeBody(
    state: ConversationUiState,
    onReplay: (Long) -> Unit,
    topicActions: TopicActions,
    onShowEarlier: () -> Unit,
    onTryAgainStart: () -> Unit,
    replyPosition: State<Int>,
    listenFirst: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.l), modifier = Modifier.padding(top = Spacing.m)) {
        if (state.phase == Phase.Active) TopicBar(state, topicActions)
        if (state.phase == Phase.Active) SessionWords(state.wordsSaid)
        if (state.earlier.isNotEmpty()) {
            EdgeTextButton(onClick = onShowEarlier) {
                Text(
                    stringResource(R.string.earlier_show),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        // The last two lines in the order they were said, so the newest sits next to the talk button.
        // No "You" label above nothing: a turn that heard no words shows no learner block.
        val words = state.yourWords?.takeIf { it.transcript.isNotBlank() }
        val question = state.question
        val wordsFirst = words != null && learnerWordsFirst(state, words, question)
        val waiting = state.isSending && state.playingMessageId == null
        if (wordsFirst && words != null) YourWords(words, state)
        TutorQuestion(state, waiting, onReplay, onTryAgainStart, replyPosition, listenFirst)
        if (waiting) ThinkingMark()
        if (!wordsFirst && words != null) YourWords(words, state)
        Spacer(Modifier.size(Spacing.m))
    }
}

@Composable
private fun TutorQuestion(
    state: ConversationUiState,
    waiting: Boolean,
    onReplay: (Long) -> Unit,
    onTryAgainStart: () -> Unit,
    replyPosition: State<Int>,
    listenFirst: Boolean,
) {
    val question = state.question
    // A streamed reply shows its words sentence by sentence as they are spoken; never ahead of the voice.
    val questionText = state.liveText ?: question?.text
    if (questionText.isNullOrBlank()) {
        // First turn, or an early reply whose first sentence is not heard yet: the tutor is getting ready.
        StartWaiting(slow = state.startSlow, onTryAgain = onTryAgainStart)
    } else {
        var revealed by remember(question?.id) { mutableStateOf(false) }
        if (hidesReply(listenFirst, state.playingMessageId != null, revealed)) {
            // Where her words will be: one muted line, so the page is not empty while she speaks.
            Text(
                stringResource(R.string.listen_first_line),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EdgeTextButton(onClick = { revealed = true }) {
                Text(
                    stringResource(R.string.show_words),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            return
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.entrance(0)) {
            val saying = state.saying
            if (saying != null && state.liveText != null) {
                SayingReply(state.liveText, saying, replyPosition)
            } else {
                ReplyText(questionText, final = state.liveText == null && !waiting, waiting = waiting)
            }
            if (question?.audio != null && state.liveText == null) {
                EdgeTextButton(
                    onClick = { onReplay(question.id) },
                    enabled = state.playingMessageId != question.id,
                ) {
                    val playing = state.playingMessageId == question.id
                    Text(stringResource(if (playing) R.string.playing else R.string.replay))
                }
            }
        }
    }
}

/**
 * Lily's reply in two levels: what comes before the last sentence in 17/26 grey, the last sentence large. While the
 * text is still arriving, or while Lily is thinking about the next turn, everything is plain 17/26.
 */
@Composable
private fun ReplyText(
    text: String,
    final: Boolean,
    waiting: Boolean,
) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val (lead, last) = if (final) splitReply(text) else "" to text
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (!final) {
            Text(
                text,
                style = ReplyLeadStyle,
                color = if (waiting) grey else MaterialTheme.colorScheme.onBackground,
            )
        } else {
            if (lead.isNotEmpty()) Text(lead, style = ReplyLeadStyle, color = grey)
            Text(last, style = TutorQuestionStyle, color = MaterialTheme.colorScheme.onBackground)
        }
    }
}

/** The rose rule with three dots: what you just said is on its way to Lily. */
@Composable
private fun ThinkingMark() {
    Row(modifier = Modifier.height(IntrinsicSize.Min).clearAndSetSemantics {}) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        Text(
            "• • •",
            style = LearnerWordsStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.m),
        )
    }
}

@Composable
private fun YourWords(
    words: ChatMessage.Learner,
    state: ConversationUiState,
) {
    val you = stringResource(R.string.you_label)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.entrance(1)) {
        Row(
            modifier =
                Modifier.height(IntrinsicSize.Min).semantics(mergeDescendants = true) {
                    contentDescription =
                        "$you: ${words.transcript}"
                },
        ) {
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
                    .clearAndSetSemantics {},
            )
            Text(
                words.transcript,
                style = LearnerWordsStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = Spacing.m),
            )
        }
        // One quiet line, after Lily has finished speaking. Nothing to tap: the rest goes to the summary.
        if (state.playingMessageId == null) words.corrections.firstOrNull()?.let { QuietCorrection(it) }
    }
}

/** One quiet line under your words, like "went, not go". It never asks for anything. */
@Composable
private fun QuietCorrection(correction: Correction) {
    Text(
        text = stringResource(R.string.correction_quiet, correction.correctedForJoin, correction.originalForJoin),
        style = SecondaryStyle,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

/** The fixed bottom zone: status line and the orb you hold to speak. */
@Composable
internal fun OrbZone(
    state: ConversationUiState,
    level: State<Float>,
    hasMic: Boolean,
    talkMode: TalkMode,
    onAskForMic: () -> Unit,
    onPress: () -> Unit,
    onTapStart: () -> Unit,
    onRelease: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = ORB_ZONE_MIN_DP.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Spacing.page, vertical = Spacing.m),
    ) {
        if (!hasMic) {
            Text(
                stringResource(R.string.mic_rationale),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = Spacing.m),
            )
            PrimaryButton(stringResource(R.string.mic_allow), onClick = onAskForMic)
            return
        }
        val orbState = orbStateOf(state)
        // A tap-mode recording nobody ends is sent after a minute, so the microphone never stays on.
        LaunchedEffect(state.tapMode) {
            if (state.tapMode) {
                delay(MAX_TAP_MILLIS)
                onRelease()
            }
        }
        StatusLine(orbState, state)
        WaveStrip(listening = orbState == OrbState.Listening, level = level)
        var fingerOnBin by remember { mutableStateOf(false) }
        val overBin = fingerOnBin && orbState == OrbState.Listening
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BIN_GAP_DP.dp),
        ) {
            // The bin sits left of the talk button while recording (centres 104 dp apart); an equal gap on the right
            // keeps the button centred. Nothing is sent after a delete, and there is no undo.
            Box(Modifier.width(BIN_SLOT_DP.dp).height(TALK_ROW_DP.dp), contentAlignment = Alignment.Center) {
                if (orbState == OrbState.Listening) {
                    DeleteBin(tapMode = state.tapMode, overBin = overBin, onDelete = onCancel)
                }
            }
            TalkButton(
                modifier = Modifier.alpha(if (orbState == OrbState.Thinking) THINKING_ALPHA else 1f),
                state = orbState,
                tapMode = state.tapMode,
                enabled = state.canTalk,
                talkMode = talkMode,
                onPress = onPress,
                onTapStart = onTapStart,
                onRelease = onRelease,
                onCancel = onCancel,
                level = level,
                overBin = overBin,
                onOverBin = { fingerOnBin = it },
            )
            Spacer(Modifier.width(BIN_SLOT_DP.dp))
        }
        val label = talkLabel(orbState, state.tapMode, talkMode)
        Text(
            text = stringResource(talkLabelText(state, label.text)),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = Spacing.s).clearAndSetSemantics {},
        )
    }
}

/**
 * While a session starts, or her answer is on its way, the talk button is off and says why; otherwise it keeps its
 * usual label. A button that is dimmed and ignores a tap must not say "Tap or hold to talk".
 */
internal fun talkLabelText(
    state: ConversationUiState,
    usual: Int,
): Int =
    when {
        state.phase == Phase.Starting -> if (state.startSlow) R.string.talk_not_ready else R.string.talk_almost_ready
        state.phase == Phase.Active && state.isSending -> R.string.talk_wait
        else -> usual
    }

@Composable
private fun StatusLine(
    orbState: OrbState,
    state: ConversationUiState,
) {
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(orbState == OrbState.Listening) {
        seconds = 0
        while (orbState == OrbState.Listening) {
            delay(1000)
            seconds++
        }
    }
    val tutor = tutorName()
    // While a session starts, the one status line is in the page above.
    if (state.phase == Phase.Starting) return
    val text =
        when (orbState) {
            OrbState.Listening -> stringResource(R.string.status_listening)
            OrbState.Thinking ->
                if (state.slowNetwork) {
                    stringResource(
                        R.string.status_slow,
                    )
                } else {
                    stringResource(R.string.status_thinking, tutor)
                }
            OrbState.Speaking -> stringResource(R.string.status_speaking, tutor)
            OrbState.Idle -> stringResource(R.string.status_hold)
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // Spoken by TalkBack whenever the state changes, so the orb does not need to be watched.
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (orbState == OrbState.Listening) {
            // The timer is for the eyes only: reading it out every second would drown out the learner.
            Text(
                text = stringResource(R.string.status_timer, seconds / 60, seconds % 60),
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/**
 * The bin left of the talk button while recording: a round 48 dp outline button (neutral, not red) with a small word
 * under it. By tap it deletes at once. By hold it is only a target ("Slide here"); the finger sliding onto it fills it
 * and the word becomes "Release to delete".
 */
@Composable
private fun DeleteBin(
    tapMode: Boolean,
    overBin: Boolean,
    onDelete: () -> Unit,
) {
    val description = stringResource(R.string.talk_delete_semantics)
    val ink = MaterialTheme.colorScheme.onSurface
    val word =
        when {
            tapMode -> R.string.talk_delete
            overBin -> R.string.talk_release_delete
            else -> R.string.talk_slide_here
        }
    Box(contentAlignment = Alignment.Center) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(BIN_DP.dp)
                    .clip(CircleShape)
                    .background(if (overBin) ink else Color.Transparent)
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .then(
                        if (tapMode) {
                            Modifier.clickable(role = Role.Button, onClick = onDelete)
                        } else {
                            Modifier
                        },
                    ).semantics { contentDescription = description },
        ) {
            Icon(
                painterResource(R.drawable.ic_trash),
                contentDescription = null,
                tint = if (overBin) MaterialTheme.colorScheme.background else ink,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            stringResource(word),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier =
                Modifier
                    .wrapContentWidth(
                        unbounded = true,
                    ).offset(y = BIN_LABEL_OFFSET_DP.dp)
                    .clearAndSetSemantics {},
        )
    }
}

/** What the talk button and the status line show: the voice counts as heard only once it really starts. */
private fun orbStateOf(state: ConversationUiState): OrbState =
    when {
        state.isRecording -> OrbState.Listening
        // Lily's words are already playing (an early reply): not "Thinking" any more.
        state.tutorHeard -> OrbState.Speaking
        state.isSending || state.phase == Phase.Ending || state.phase == Phase.Starting ||
            state.playingMessageId != null -> OrbState.Thinking
        else -> OrbState.Idle
    }

/**
 * Her new reply never sits above the words it answers. While it is still being said, its text is only in
 * [ConversationUiState.liveText] (the message follows later), so [question] is still the older question: order by
 * the live text, not by the message list, or the reply would jump from above to below when its message arrives.
 */
internal fun learnerWordsFirst(
    state: ConversationUiState,
    words: ChatMessage.Learner,
    question: ChatMessage.Tutor?,
): Boolean =
    question == null ||
        state.liveText != null ||
        state.messages.indexOf(words) < state.messages.indexOf(question)
