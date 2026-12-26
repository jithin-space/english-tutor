package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.BetterWayCard
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.LearnerWordsStyle
import io.github.jithinspace.englishtutor.ui.theme.MayaTextStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private const val YOU_MAX_WIDTH = 0.86f
private val TURN_GAP = 16.dp
private val PORTRAIT = 24.dp
private val LINE = 12.dp

/** Where Maya's reply is on the page: its text, a held place (two grey lines), or a held place under the old turn. */
internal enum class MayaSlot { Text, Held, HeldBelow }

/**
 * The reply is awaited when the learner's turn is on its way and what she says now is not here yet. The place is
 * held in her block when the learner's new words are already shown (an early reply), else under the old turn.
 */
internal fun mayaSlot(state: ConversationUiState): MayaSlot {
    val question = state.question
    val awaited = state.isSending && state.liveText == null && question?.id != state.playingMessageId
    if (!awaited) return MayaSlot.Text
    val words = state.yourWords ?: return MayaSlot.HeldBelow
    val newWords = question == null || state.messages.indexOf(words) > state.messages.indexOf(question)
    return if (newWords) MayaSlot.Held else MayaSlot.HeldBelow
}

/** One turn in a fixed order: what you said, the better way, then her reply. */
@Composable
internal fun PracticeTurn(
    state: ConversationUiState,
    words: ChatMessage.Learner?,
    onReplay: (Long) -> Unit,
    onTryAgainStart: () -> Unit,
    listenFirst: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TURN_GAP)) {
        if (words != null) YourTurn(words)
        MayaTurn(state, mayaSlot(state), onReplay, onTryAgainStart, listenFirst)
    }
}

/** YOU on the right in a soft block, the correction card under it, right-aligned, because it belongs to it. */
@Composable
private fun YourTurn(words: ChatMessage.Learner) {
    val you = stringResource(R.string.you_label)
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            val limit = maxWidth * YOU_MAX_WIDTH
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    you.uppercase(),
                    style = EyebrowStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {},
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    words.transcript,
                    style = LearnerWordsStyle,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier =
                        Modifier
                            .widthIn(max = limit)
                            .background(TutorTheme.colors.chosenFill, YouShape)
                            .padding(horizontal = Spacing.l, vertical = Spacing.m)
                            .semantics { contentDescription = "$you: ${words.transcript}" },
                )
            }
        }
        words.corrections.firstOrNull()?.let {
            Spacer(Modifier.height(Spacing.s))
            BetterWayCard(said = it.originalForJoin, better = it.correctedForJoin)
        }
    }
}

private val YouShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 4.dp, bottomStart = 16.dp)

@Composable
private fun MayaTurn(
    state: ConversationUiState,
    slot: MayaSlot,
    onReplay: (Long) -> Unit,
    onTryAgainStart: () -> Unit,
    listenFirst: Boolean,
) {
    val question = state.question
    val text = state.liveText ?: question?.text
    if (slot == MayaSlot.Held) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MayaHeader(replay = null)
            ReplyPlaceholder()
        }
        return
    }
    if (text.isNullOrBlank()) {
        // First turn: the tutor is getting ready.
        StartWaiting(slow = state.startSlow, onTryAgain = onTryAgainStart)
        return
    }
    var revealed by remember(question?.id) { mutableStateOf(false) }
    val hidden = slot == MayaSlot.Text && hidesReply(listenFirst, state.playingMessageId != null, revealed)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MayaHeader(replay = if (slot == MayaSlot.Text) replayOf(state, onReplay) else null)
        if (hidden) ListenFirst(onShow = { revealed = true }) else MayaBlock(text, state)
    }
    // The next reply is awaited, and her new words are not here yet: the old turn stays, its next place is held.
    if (slot == MayaSlot.HeldBelow) ReplyPlaceholder()
}

@Composable
private fun MayaBlock(
    text: String,
    state: ConversationUiState,
) {
    val saying = state.saying
    if (saying != null && state.liveText != null) {
        SayingReply(state.liveText, saying)
    } else {
        Text(text, style = MayaTextStyle, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun ListenFirst(onShow: () -> Unit) {
    // Where her words will be: one muted line, so the page is not empty while she speaks.
    Text(
        stringResource(R.string.listen_first_line),
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    EdgeTextButton(onClick = onShow) {
        Text(
            stringResource(R.string.show_words),
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** The replay link, only for a reply that has its sound and is not being said now. */
@Composable
private fun replayOf(
    state: ConversationUiState,
    onReplay: (Long) -> Unit,
): (@Composable () -> Unit)? {
    val question = state.question ?: return null
    if (question.audio == null || state.liveText != null) return null
    val playing = state.playingMessageId == question.id
    return {
        Text(
            stringResource(if (playing) R.string.playing else R.string.replay),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textDecoration = TextDecoration.Underline,
            modifier =
                Modifier
                    .heightIn(min = 48.dp)
                    .clickable(enabled = !playing, role = Role.Button) { onReplay(question.id) }
                    .padding(horizontal = Spacing.s)
                    .wrapContentHeight(Alignment.CenterVertically),
        )
    }
}

/** Her small portrait and name in caps on the left; the quiet replay link on the right. */
@Composable
private fun MayaHeader(replay: (@Composable () -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Image(
            painterResource(R.drawable.lily_face),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(PORTRAIT).clip(CircleShape),
        )
        Spacer(Modifier.width(Spacing.s))
        Text(tutorName().uppercase(), style = EyebrowStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        replay?.invoke()
    }
}

/** Two grey lines where her sentences will be; they are replaced in the same place. Silent for TalkBack. */
@Composable
private fun ReplyPlaceholder() {
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.padding(vertical = 4.dp).clearAndSetSemantics {},
    ) {
        PlaceholderLine(0.92f)
        PlaceholderLine(0.6f)
    }
}

@Composable
private fun PlaceholderLine(share: Float) {
    Spacer(
        Modifier
            .fillMaxWidth(share)
            .height(LINE)
            .clip(RoundedCornerShape(LINE / 2))
            .background(TutorTheme.colors.chosenFill),
    )
}
