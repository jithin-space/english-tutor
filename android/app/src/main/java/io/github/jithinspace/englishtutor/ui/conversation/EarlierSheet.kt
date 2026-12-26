package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Correction
import io.github.jithinspace.englishtutor.ui.components.AppSheet
import io.github.jithinspace.englishtutor.ui.components.LilyMark
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.ReplyLeadStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private const val LEARNER_WIDTH_DP = 320
private const val LILY_MARK_DP = 20

/** The turns the earlier view shows, oldest first: a turn in which no words were heard is left out. */
internal fun earlierTurns(messages: List<ChatMessage>): List<ChatMessage> =
    messages.filterNot { it is ChatMessage.Learner && it.transcript.isBlank() }

/**
 * "Show earlier": the whole conversation of this session, oldest first and scrolled to the newest turn. Lily's lines
 * sit flush left with a small lily mark; yours are a soft block pushed to the right, with the quiet correction inside.
 * Closing it changes nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EarlierSheet(
    messages: List<ChatMessage>,
    onDismiss: () -> Unit,
) {
    val turns = earlierTurns(messages)
    val listState = rememberLazyListState()
    LaunchedEffect(turns.size) { if (turns.isNotEmpty()) listState.scrollToItem(turns.lastIndex) }
    AppSheet(onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.fillMaxHeight(SHEET_HEIGHT).navigationBarsPadding().padding(horizontal = Spacing.page),
        ) {
            Text(
                stringResource(R.string.earlier_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
                contentPadding = PaddingValues(bottom = Spacing.m),
                modifier = Modifier.weight(1f),
            ) {
                items(turns.size, key = { turns[it].id }) { EarlierTurn(turns[it]) }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.plan_close), fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

private const val SHEET_HEIGHT = 0.8f

@Composable
private fun EarlierTurn(message: ChatMessage) {
    when (message) {
        is ChatMessage.Tutor -> LilyLine(message.text)
        is ChatMessage.Learner -> LearnerBlock(message)
        is ChatMessage.TopicChange ->
            Text(
                stringResource(R.string.practice_new_topic, message.topic).uppercase(),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
    }
}

@Composable
private fun LilyLine(text: String) {
    val said = stringResource(R.string.transcript_tutor_said, tutorName(), text)
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said },
    ) {
        LilyMark(LILY_MARK_DP.dp, open = false, modifier = Modifier.padding(top = 3.dp))
        Text(text, style = ReplyLeadStyle, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun LearnerBlock(message: ChatMessage.Learner) {
    val correction = message.corrections.firstOrNull()
    val said =
        correction?.let {
            stringResource(
                R.string.transcript_you_said_correction,
                message.transcript,
                it.correctedForJoin,
                it.originalForJoin,
            )
        } ?: stringResource(R.string.transcript_you_said, message.transcript)
    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier =
                Modifier
                    .widthIn(max = LEARNER_WIDTH_DP.dp)
                    .clip(LearnerBlockShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = Spacing.m, vertical = Spacing.s)
                    .clearAndSetSemantics { contentDescription = said },
        ) {
            Text(message.transcript, style = SecondaryStyle, color = MaterialTheme.colorScheme.onBackground)
            correction?.let { QuietCorrection(it) }
        }
    }
}

private val LearnerBlockShape =
    RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 2.dp)

/** One quiet line inside the learner's block, like "went, not go". It never asks for anything. */
@Composable
private fun QuietCorrection(correction: Correction) {
    Text(
        text = stringResource(R.string.correction_quiet, correction.correctedForJoin, correction.originalForJoin),
        style = SecondaryStyle,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onBackground,
    )
}
