package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackBlock
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackViewModel
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** End of a session: one focus line in display type, then what went well and what to work on. */
@Composable
internal fun SummaryPanel(
    summary: SessionSummary,
    sessionId: String?,
    feedback: FeedbackViewModel,
    onNewSession: () -> Unit,
    onHome: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.entrance(0)) {
            Text(
                stringResource(R.string.summary_title).uppercase(),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                summary.focusNext.firstOrNull() ?: stringResource(R.string.summary_default_focus),
                style = DisplayStyle,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(summary.summary, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.l), modifier = Modifier.entrance(1)) {
            SummarySection(stringResource(R.string.summary_strengths), summary.strengths)
            if (summary.errors.isEmpty()) {
                // Empty state: nothing to correct this time.
                SummarySection(
                    stringResource(R.string.summary_errors),
                    listOf(stringResource(R.string.summary_no_corrections)),
                )
            } else {
                SummarySection(
                    stringResource(R.string.summary_errors),
                    summary.errors.map { stringResource(R.string.summary_error_line, it.example, it.fix) },
                )
            }
            SummarySection(stringResource(R.string.summary_focus), summary.focusNext.drop(1))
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
private fun SummarySection(
    title: String,
    lines: List<String>,
) {
    if (lines.isEmpty()) return
    Column {
        Text(
            title.uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = Spacing.s))
        lines.forEach {
            Text(
                it,
                style = RowTitleStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(vertical = Spacing.m),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
    }
}
