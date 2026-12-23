package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
import io.github.jithinspace.englishtutor.ui.components.LilyMark
import io.github.jithinspace.englishtutor.ui.components.OrbState
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.TalkButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.components.talkLabel
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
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
private const val CANCEL_SLOT_DP = 96
private const val THINKING_ALPHA = 0.55f
private val GETTING_READY_LILY = 144.dp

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
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.l), modifier = Modifier.padding(top = Spacing.m)) {
        if (state.phase == Phase.Active) TopicBar(state, topicActions)
        if (state.earlier.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Eyebrow(stringResource(R.string.earlier_title), MaterialTheme.colorScheme.onSurfaceVariant)
                EarlierList(state.earlier)
            }
        }
        // The last two lines in the order they were said, so the newest sits next to the talk button.
        // No "You" label above nothing: a turn that heard no words shows no learner block.
        val words = state.yourWords?.takeIf { it.transcript.isNotBlank() }
        val question = state.question
        val wordsFirst =
            words != null && question != null && state.messages.indexOf(words) < state.messages.indexOf(question)
        val waiting = state.isSending && state.playingMessageId == null
        if (wordsFirst && words != null) YourWords(words, state)
        TutorQuestion(state, waiting, onReplay)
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
) {
    val question = state.question
    // A streamed reply shows its words sentence by sentence as they are spoken; never ahead of the voice.
    val questionText = state.liveText ?: question?.text
    if (questionText == null) {
        // First turn: the tutor is getting ready.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.fillMaxWidth().entrance(0),
        ) {
            LilyMark(GETTING_READY_LILY, open = false)
            Text(
                stringResource(R.string.practice_getting_ready, tutorName()),
                style = GettingReadyStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.entrance(0)) {
            ReplyText(questionText, final = state.liveText == null && !waiting, waiting = waiting)
            if (question?.audio != null && state.liveText == null) {
                TextButton(
                    onClick = { onReplay(question.id) },
                    enabled = state.playingMessageId != question.id,
                    modifier = Modifier.heightIn(min = 48.dp),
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

@Composable
private fun Eyebrow(
    text: String,
    color: Color,
) {
    Text(text.uppercase(), style = EyebrowStyle, color = color, modifier = Modifier.semantics { heading() })
}

@Composable
private fun EarlierList(earlier: List<ChatMessage>) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    earlier.forEach { message ->
        when (message) {
            is ChatMessage.TopicChange ->
                Text(
                    stringResource(R.string.practice_new_topic, message.topic).uppercase(),
                    style = EyebrowStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Spacing.s),
                )
            is ChatMessage.Tutor -> EarlierLine(tutorName(), message.text)
            is ChatMessage.Learner -> EarlierLine(stringResource(R.string.you_label), message.transcript)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun EarlierLine(
    who: String,
    text: String,
) {
    Column(modifier = Modifier.padding(vertical = Spacing.s)) {
        Text(who, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** One quiet line under your words, like "went, not go". It never asks for anything. */
@Composable
private fun QuietCorrection(correction: Correction) {
    Text(
        text = stringResource(R.string.correction_quiet, correction.corrected, correction.original),
        style = SecondaryStyle,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.tertiary,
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
        val orbState =
            when {
                state.isRecording -> OrbState.Listening
                // Lily's words are already playing (an early reply): not "Thinking" any more.
                state.playingMessageId != null -> OrbState.Speaking
                state.isSending || state.phase == Phase.Ending || state.phase == Phase.Starting -> OrbState.Thinking
                else -> OrbState.Idle
            }
        // A tap-mode recording nobody ends is sent after a minute, so the microphone never stays on.
        LaunchedEffect(state.tapMode) {
            if (state.tapMode) {
                delay(MAX_TAP_MILLIS)
                onRelease()
            }
        }
        StatusLine(orbState, state)
        WaveStrip(listening = orbState == OrbState.Listening, level = level)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            // Cancel sits left of the talk button in tap mode; an equal gap on the right keeps the button centred.
            Box(Modifier.width(CANCEL_SLOT_DP.dp), contentAlignment = Alignment.CenterEnd) {
                if (orbState == OrbState.Listening && state.tapMode) CancelRecordingButton(onCancel)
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
            )
            Spacer(Modifier.width(CANCEL_SLOT_DP.dp))
        }
        val label = talkLabel(orbState, state.tapMode, talkMode)
        Text(
            text = stringResource(label.text),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = Spacing.s).clearAndSetSemantics {},
        )
        if (orbState == OrbState.Listening && !state.tapMode) {
            Text(
                text = stringResource(R.string.talk_slide_hint),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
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

@Composable
private fun CancelRecordingButton(onCancel: () -> Unit) {
    val description = stringResource(R.string.talk_cancel_semantics)
    OutlinedButton(
        onClick = onCancel,
        shape = CircleShape,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 96.dp).semantics { contentDescription = description },
    ) {
        Text(stringResource(R.string.talk_cancel), fontWeight = FontWeight.SemiBold)
    }
}
