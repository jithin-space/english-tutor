package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.LilyMark
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackBlock
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackViewModel
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private const val MS_PER_MINUTE = 60_000L

/** Whole minutes of a session for the first number on the Summary: at least 1. */
internal fun sessionMinutes(elapsedMillis: Long?): Int =
    ((elapsedMillis ?: 0L) / MS_PER_MINUTE).toInt().coerceAtLeast(1)

/**
 * End of a session, with little text: a title, three numbers, what to practise, one thing that went well, what is
 * next and "How did it feel?". The paragraph, all strengths and the talking share are behind "See details". The two
 * buttons are pinned below this panel by the screen ([SummaryButtons]).
 */
private const val LARGE_TEXT = 1.3f
private val LILY_SIZE = 72.dp

@Composable
internal fun SummaryPanel(
    summary: SessionSummary,
    minutes: Int,
    sessionId: String?,
    feedback: FeedbackViewModel,
) {
    var details by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().entrance(0)) {
            Text(
                stringResource(R.string.summary_done_eyebrow),
                style = DisplayStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            // Decorative, and dropped at large text so the heading keeps its room.
            if (LocalConfiguration.current.fontScale <= LARGE_TEXT) LilyMark(LILY_SIZE, open = true)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xl), modifier = Modifier.entrance(1)) {
            if (summary.hasSpeech) {
                SummaryNumbers(minutes, summary.learnerWords, summary.currentStreakDays)
                FixSection(summary.errors)
                summary.strengths.firstOrNull()?.let { StrengthChips(listOf(it), hidden = 0, onShowAll = {}) }
                NextTimeSection(summary, max = 1, withTip = false)
            } else {
                Text(
                    stringResource(R.string.summary_too_short),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (sessionId != null) FeedbackBlock(sessionId, feedback, Modifier.entrance(2))
        if (summary.hasSpeech) {
            EdgeTextButton(onClick = { details = !details }) {
                Text(stringResource(if (details) R.string.summary_hide_details else R.string.summary_see_details))
            }
            if (details) SummaryDetails(summary)
        }
    }
}

/** Everything the short Summary leaves out: the paragraph, all strengths, the tips and the share of talking. */
@Composable
private fun SummaryDetails(summary: SessionSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
        Text(
            summary.summary,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        SpokeSection(summary)
        WentWellSection(summary.strengths)
        NextTimeSection(summary, max = Int.MAX_VALUE, withTip = true)
    }
}

/** Minutes, words and day streak: three equal columns, no boxes. */
@Composable
private fun SummaryNumbers(
    minutes: Int,
    words: Int,
    streak: Int,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        NumberColumn(minutes, R.string.summary_stat_minutes, Modifier.weight(1f))
        NumberColumn(words, R.string.summary_stat_words, Modifier.weight(1f))
        NumberColumn(streak, R.string.summary_stat_streak, Modifier.weight(1f))
    }
}

@Composable
private fun NumberColumn(
    value: Int,
    label: Int,
    modifier: Modifier,
) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(
            value.toString(),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(stringResource(label), style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "Practise again" and "Back to Home", pinned at the bottom of the screen with a line above. */
@Composable
internal fun SummaryButtons(
    onNewSession: () -> Unit,
    onHome: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
            modifier = Modifier.padding(horizontal = Spacing.page, vertical = Spacing.s),
        ) {
            PrimaryButton(stringResource(R.string.practise_again), onClick = onNewSession)
            TextButton(onClick = onHome, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.back_to_home), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
