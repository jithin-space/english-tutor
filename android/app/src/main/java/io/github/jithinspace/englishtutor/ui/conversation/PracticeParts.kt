package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Correction
import io.github.jithinspace.englishtutor.ui.components.Orb
import io.github.jithinspace.englishtutor.ui.components.OrbState
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.LearnerWordsStyle
import io.github.jithinspace.englishtutor.ui.theme.NoteShape
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.SheetShape
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorQuestionStyle
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import kotlinx.coroutines.delay

/** Above this system font scale, "Earlier in this session" moves into the overflow menu (token sheet). */
private const val LARGE_TEXT_SCALE = 1.3f
private const val ORB_ZONE_MIN_DP = 200

@Composable
internal fun PracticeTopBar(
    state: ConversationUiState,
    showEarlierInMenu: Boolean,
    earlier: List<ChatMessage>,
    onOpenSettings: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var sheetOpen by remember { mutableStateOf(false) }
    val largeText = LocalConfiguration.current.fontScale > LARGE_TEXT_SCALE
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = Spacing.page, end = Spacing.s),
    ) {
        Text(
            text = stringResource(R.string.default_tutor_name),
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        SessionTimer(state)
        Box {
            TextButton(onClick = { menuOpen = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(
                    painterResource(R.drawable.ic_dots_three),
                    contentDescription = stringResource(R.string.more_options),
                    modifier = Modifier.size(24.dp),
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                if (largeText && showEarlierInMenu) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.earlier_title)) },
                        onClick = {
                            menuOpen = false
                            sheetOpen = true
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings_title)) },
                    onClick = {
                        menuOpen = false
                        onOpenSettings()
                    },
                )
            }
        }
    }
    if (sheetOpen) EarlierSheet(earlier, onDismiss = { sheetOpen = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EarlierSheet(
    earlier: List<ChatMessage>,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = SheetShape) {
        Column(modifier = Modifier.padding(Spacing.page), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            EarlierList(earlier)
        }
    }
}

/** The exchange in focus, then (at normal text size) the earlier ones. */
@Composable
internal fun PracticeBody(
    state: ConversationUiState,
    onReplay: (Long) -> Unit,
    onSayAgain: (Correction) -> Unit,
) {
    val largeText = LocalConfiguration.current.fontScale > LARGE_TEXT_SCALE
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.l), modifier = Modifier.padding(top = Spacing.m)) {
        state.topic?.let { TopicRow(it) }
        val question = state.question
        if (question == null) {
            // First turn: the tutor is getting ready.
            Text(
                stringResource(R.string.practice_getting_ready, stringResource(R.string.default_tutor_name)),
                style = TutorQuestionStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.entrance(0),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.entrance(0)) {
                Text(question.text, style = TutorQuestionStyle, color = MaterialTheme.colorScheme.onBackground)
                if (question.audio != null) {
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
        state.yourWords?.let { words ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.entrance(1)) {
                Eyebrow(stringResource(R.string.you_label), MaterialTheme.colorScheme.primary)
                Text(words.transcript, style = LearnerWordsStyle, color = MaterialTheme.colorScheme.onBackground)
                words.corrections.forEach { CorrectionNote(it, onSayAgain = { onSayAgain(it) }) }
            }
        }
        if (!largeText && state.earlier.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Eyebrow(stringResource(R.string.earlier_title), MaterialTheme.colorScheme.onSurfaceVariant)
                EarlierList(state.earlier)
            }
        }
        Spacer(Modifier.size(Spacing.m))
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
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    earlier.forEach { message ->
        val (who, text) =
            when (message) {
                is ChatMessage.Tutor -> stringResource(R.string.default_tutor_name) to message.text
                is ChatMessage.Learner -> stringResource(R.string.you_label) to message.transcript
            }
        Column(modifier = Modifier.padding(vertical = Spacing.s)) {
            Text(who, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurface)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

/** Blue note under your sentence: the wrong words underlined, the fix, why, and "Say it again". */
@Composable
private fun CorrectionNote(
    correction: Correction,
    onSayAgain: () -> Unit,
) {
    val blue = MaterialTheme.colorScheme.tertiary
    val line =
        buildAnnotatedString {
            withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(correction.original) }
            append("  →  ")
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(correction.corrected) }
        }
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.tertiaryContainer, NoteShape)
                .border(BorderStroke(1.dp, TutorTheme.colors.correctionBorder), NoteShape)
                .padding(Spacing.m),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.Top) {
            Icon(
                painterResource(R.drawable.ic_pencil_simple),
                contentDescription = stringResource(R.string.correction_label),
                tint = blue,
                modifier = Modifier.size(24.dp),
            )
            Text(line, style = MaterialTheme.typography.bodyMedium, color = blue)
        }
        if (correction.explanation.isNotBlank()) {
            Text(correction.explanation, style = SecondaryStyle, color = blue)
        }
        TextButton(onClick = onSayAgain, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(
                painterResource(R.drawable.ic_arrow_counter_clockwise),
                contentDescription = null,
                tint = blue,
                modifier = Modifier.size(20.dp),
            )
            Text(stringResource(R.string.say_it_again), color = blue, modifier = Modifier.padding(start = Spacing.s))
        }
    }
}

/** The fixed bottom zone: status line and the orb you hold to speak. */
@Composable
internal fun OrbZone(
    state: ConversationUiState,
    level: State<Float>,
    hasMic: Boolean,
    onAskForMic: () -> Unit,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    onEnd: () -> Unit,
    onCancelAndEnd: () -> Unit,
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
                state.isSending || state.phase == Phase.Ending || state.phase == Phase.Starting -> OrbState.Thinking
                state.playingMessageId != null -> OrbState.Speaking
                else -> OrbState.Idle
            }
        StatusLine(orbState, state)
        WaveStrip(listening = orbState == OrbState.Listening, level = level)
        HoldToSpeakOrb(
            orbState = orbState,
            enabled = state.canTalk,
            onPress = onPress,
            onRelease = onRelease,
        )
        Spacer(Modifier.height(Spacing.m))
        EndSessionButton(state, onEnd = onEnd, onCancelAndEnd = onCancelAndEnd)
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
    val tutor = stringResource(R.string.default_tutor_name)
    val text =
        when (orbState) {
            OrbState.Listening -> stringResource(R.string.status_listening)
            OrbState.Thinking ->
                stringResource(if (state.slowNetwork) R.string.status_slow else R.string.status_thinking)
            OrbState.Speaking -> stringResource(R.string.status_speaking, tutor)
            OrbState.Idle ->
                state.sayAgain?.let { stringResource(R.string.status_say_again, it) }
                    ?: stringResource(R.string.status_hold)
        }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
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
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun HoldToSpeakOrb(
    orbState: OrbState,
    enabled: Boolean,
    onPress: () -> Unit,
    onRelease: () -> Unit,
) {
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val description = stringResource(R.string.hold_to_speak)
    val toggleLabel = stringResource(R.string.talkback_toggle_recording)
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
    Orb(
        state = orbState,
        modifier =
            Modifier
                .semantics {
                    contentDescription = description
                    role = Role.Button
                    if (!enabled) disabled()
                    // TalkBack cannot hold a press: a double tap starts recording and the next one sends it.
                    onClick(label = toggleLabel) {
                        if (orbState == OrbState.Listening) currentOnRelease() else currentOnPress()
                        true
                    }
                }.then(gestures),
    )
}

/** "TOPIC  my trip to Kochi": the topic the learner chose, one line, above the tutor's question (#101). */
@Composable
internal fun TopicRow(topic: String) {
    val label = stringResource(R.string.practice_topic_label)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$label: $topic" },
    ) {
        Text(label.uppercase(), style = EyebrowStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            topic,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
