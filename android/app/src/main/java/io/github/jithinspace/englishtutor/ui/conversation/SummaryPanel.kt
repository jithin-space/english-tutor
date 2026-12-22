package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackBlock
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackViewModel
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private const val INTRO_LINES = 3

/** End of a session (spec v2, #39): intro, who spoke, streak, what went well, what to fix, what is next. */
@Composable
internal fun SummaryPanel(
    summary: SessionSummary,
    topic: String?,
    sessionId: String?,
    feedback: FeedbackViewModel,
    onNewSession: () -> Unit,
    onHome: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        Intro(summary, topic, Modifier.entrance(0))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xl), modifier = Modifier.entrance(1)) {
            if (summary.hasSpeech) {
                SpokeSection(summary)
                StreakRow(summary.currentStreakDays, summary.practisedToday)
                WentWellSection(summary.strengths)
                FixSection(summary.errors)
                NextTimeSection(summary)
            } else {
                Text(
                    stringResource(R.string.summary_too_short),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (sessionId != null) FeedbackBlock(sessionId, feedback, Modifier.entrance(2))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.entrance(3)) {
            PrimaryButton(stringResource(R.string.practise_again), onClick = onNewSession)
            TextButton(onClick = onHome, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.back_to_home), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Intro(
    summary: SessionSummary,
    topic: String?,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // Only a text that is really cut off gets "Show more".
    var cutOff by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = modifier) {
        Text(
            stringResource(R.string.summary_done_eyebrow).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        if (!topic.isNullOrBlank()) {
            Text(topic, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            summary.summary,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = if (expanded) Int.MAX_VALUE else INTRO_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) cutOff = it.hasVisualOverflow },
        )
        if (cutOff || expanded) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(if (expanded) R.string.summary_show_less else R.string.summary_show_more))
            }
        }
    }
}
