package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Correction
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.LearnerWordsStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorQuestionStyle
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

private const val FOLLOW_DP = 24
private const val FADE_DP = 36
private const val LEARNER_WIDTH_DP = 320

/**
 * The conversation: newest text at the bottom, older turns above, fading out at the top edge. The list follows new
 * text only while the reader is at the bottom (within 24 dp); scrolled up, it stays where it is and "Back to now"
 * appears, with a rose dot once Lily has said something new. Pressing the talk button always jumps to the bottom.
 * Only this list scrolls: the timer, the topic line and the talk button stay put.
 */
@Composable
internal fun ConversationList(
    state: ConversationUiState,
    onReplay: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = transcriptRows(state)
    val listState = rememberLazyListState()
    val reduceMotion = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    val followPx = with(LocalDensity.current) { FOLLOW_DP.dp.toPx() }
    val atBottom by remember(followPx) {
        derivedStateOf { distanceFromBottom(listState) <= followPx }
    }
    // Saved, so turning the phone while scrolled up keeps the reader where they were.
    var following by rememberSaveable { mutableStateOf(true) }
    var hasNew by rememberSaveable { mutableStateOf(false) }
    // The reader decides: a finished scroll (by hand) sets whether new text is followed.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.filter { !it }.collect {
            following = atBottom
            if (following) hasNew = false
        }
    }
    val latestLily = rows.lastOrNull { it is TranscriptRow.Lily } as? TranscriptRow.Lily
    val growth = Triple(rows.size, latestLily?.id, latestLily?.text?.length)
    LaunchedEffect(growth) {
        if (following) listState.scrollToEnd(rows.lastIndex) else hasNew = true
    }
    // Pressing the talk button: always to the bottom, without animation.
    LaunchedEffect(state.isRecording) {
        if (state.isRecording) {
            following = true
            hasNew = false
            listState.scrollToEnd(rows.lastIndex)
        }
    }
    Box(modifier = modifier) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.fillMaxWidth().fadeTopEdge(),
            contentPadding =
                PaddingValues(start = Spacing.page, end = Spacing.page, top = Spacing.m, bottom = Spacing.l),
        ) {
            items(rows.size, key = { rows[it].key }) { index -> TranscriptItem(rows[index], onReplay) }
        }
        if (!atBottom) {
            BackToNow(
                hasNew = hasNew,
                onClick = {
                    following = true
                    hasNew = false
                    scope.launch { listState.scrollToEnd(rows.lastIndex, animate = !reduceMotion) }
                },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.m),
            )
        }
    }
}

/**
 * Scrolls so that the end of the last row is at the bottom. A row taller than the area (a long reply at large text)
 * is scrolled to its end too, so the newest words stay in view and the list keeps following them.
 */
internal suspend fun LazyListState.scrollToEnd(
    lastIndex: Int,
    animate: Boolean = false,
) {
    val last = lastIndex.coerceAtLeast(0)
    if (animate) animateScrollToItem(last) else scrollToItem(last)
    val rest = distanceFromBottom(this)
    if (rest in 1 until Int.MAX_VALUE) scrollBy(rest.toFloat())
}

/** How far the end of the list is below the bottom of the area, in pixels; 0 when the end is in view. */
internal fun distanceFromBottom(state: LazyListState): Int {
    val info = state.layoutInfo
    val last = info.visibleItemsInfo.lastOrNull() ?: return 0
    if (last.index != info.totalItemsCount - 1) return Int.MAX_VALUE
    return (last.offset + last.size - (info.viewportEndOffset - info.afterContentPadding)).coerceAtLeast(0)
}

/** Older turns move up and fade out at the top edge; the fade is static, so reduced motion keeps it. */
private fun Modifier.fadeTopEdge(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, endY = FADE_DP.dp.toPx()),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun BackToNow(
    hasNew: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.back_to_now_description)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onBackground)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = Spacing.l)
                .clearAndSetSemantics { contentDescription = description },
    ) {
        Text(
            stringResource(R.string.back_to_now),
            style = SecondaryStyle,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.background,
        )
        if (hasNew) Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
    }
}

@Composable
private fun TranscriptItem(
    row: TranscriptRow,
    onReplay: (Long) -> Unit,
) {
    when (row) {
        TranscriptRow.Preparing ->
            Text(
                stringResource(R.string.practice_getting_ready, tutorName()),
                style = TutorQuestionStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        is TranscriptRow.Lily -> LilyTurn(row, onReplay)
        is TranscriptRow.Learner -> LearnerTurn(row)
        is TranscriptRow.Topic ->
            Text(
                stringResource(R.string.practice_new_topic, row.topic).uppercase(),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
    }
}

/** Lily's line: flush left with a small lily mark and no background. The latest one is big, earlier ones muted. */
@Composable
private fun LilyTurn(
    row: TranscriptRow.Lily,
    onReplay: (Long) -> Unit,
) {
    val said = stringResource(R.string.transcript_tutor_said, tutorName(), row.text)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            modifier =
                Modifier.clearAndSetSemantics {
                    contentDescription =
                        said
                },
        ) {
            LilyMark(modifier = Modifier.padding(top = if (row.latest) 10.dp else 3.dp))
            Text(
                row.text,
                style = if (row.latest) TutorQuestionStyle else SecondaryStyle,
                color =
                    if (row.latest) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
        if (row.replayable) {
            TextButton(
                onClick = { onReplay(row.id) },
                enabled = !row.playing,
                modifier = Modifier.heightIn(min = 48.dp).padding(start = LILY_INDENT_DP.dp),
            ) {
                Text(stringResource(if (row.playing) R.string.playing else R.string.replay))
            }
        }
    }
}

/**
 * The learner's words: a soft block set in from the left and pushed right, one square corner (bottom right). The
 * correction line lives inside the block. For TalkBack the turn is one item: "You said ..., correction went, not go".
 */
@Composable
private fun LearnerTurn(row: TranscriptRow.Learner) {
    val said =
        row.correction?.let {
            stringResource(
                R.string.transcript_you_said_correction,
                row.text,
                it.corrected,
                it.original,
            )
        }
            ?: stringResource(R.string.transcript_you_said, row.text)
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
            Text(
                row.text,
                style = if (row.latest) LearnerWordsStyle else SecondaryStyle,
                color = MaterialTheme.colorScheme.onBackground,
            )
            row.correction?.let { QuietCorrection(it) }
        }
    }
}

private val LearnerBlockShape =
    RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 2.dp)
private const val LILY_INDENT_DP = 28

/** One quiet line inside the learner's block, like "went, not go". It never asks for anything. */
@Composable
private fun QuietCorrection(correction: Correction) {
    Text(
        text = stringResource(R.string.correction_quiet, correction.corrected, correction.original),
        style = SecondaryStyle,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.tertiary,
    )
}
