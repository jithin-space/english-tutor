package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.SummaryAction
import io.github.jithinspace.englishtutor.data.SummaryPart
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackBlock
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackViewModel
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.PillShape
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme

private const val MS_PER_MINUTE = 60_000L

/** Whole minutes of a session for the first number on the Summary: at least 1. */
internal fun sessionMinutes(elapsedMillis: Long?): Int =
    ((elapsedMillis ?: 0L) / MS_PER_MINUTE).toInt().coerceAtLeast(1)

/**
 * End of a session, with little text: a title, three numbers, what to practise, one thing that went well, what is
 * next and "How did it feel?". The paragraph, all strengths and the talking share are behind "See details". The two
 * buttons are pinned below this panel by the screen ([SummaryButtons]).
 */
@Composable
internal fun SummaryPanel(
    summary: SessionSummary,
    minutes: Int,
    week: List<PracticeDay>,
    sessionId: String?,
    feedback: FeedbackViewModel,
    tip: TipActions,
    spoken: SpokenNow = SpokenNow(),
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        if (summary.hasSpeech) {
            SpokenPart(SummaryPart.HowItWent, spoken) {
                SummaryHeader(
                    summary.summary,
                    Modifier.entrance(0),
                    summary.spoken.joinToString(" ") { it.text }.takeIf { it.isNotBlank() },
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.l), modifier = Modifier.entrance(1)) {
                TalkingCard(summary, minutes)
                if (week.isNotEmpty()) WeekCard(week, summary.currentStreakDays, summary.practisedToday)
                SpokenPart(SummaryPart.WentWell, spoken) { WentWellSection(summary.strengths) }
                summary.words?.let { SummaryWords(it, summary.wordsSaid) }
                SpokenPart(SummaryPart.WorthFixing, spoken) {
                    if (summary.errors.isEmpty()) NothingToFixCard() else FixSection(summary.errors)
                }
                SpokenPart(SummaryPart.NextStep, spoken) { NextTimeSection(summary, max = 1, withTip = true) }
                summary.toneTip?.let { ToneTipSection(it, tip) }
            }
        } else {
            Text(
                stringResource(R.string.summary_done_eyebrow),
                style = DisplayStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.summary_too_short),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (sessionId != null) FeedbackBlock(sessionId, feedback, Modifier.entrance(2))
    }
}

/** "Nothing to fix today": shown instead of "Worth fixing" when the server sent no fix. */
@Composable
private fun NothingToFixCard() {
    val success = TutorTheme.colors.success
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        SectionEyebrow(stringResource(R.string.summary_nothing_eyebrow))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .border(2.dp, success, RoundedCornerShape(16.dp))
                    .padding(Spacing.m)
                    .semantics(mergeDescendants = true) {},
        ) {
            Icon(painterResource(R.drawable.ic_check), null, tint = success, modifier = Modifier.size(28.dp))
            Column {
                Text(stringResource(R.string.summary_nothing_title), style = RowTitleStyle)
                Text(
                    stringResource(R.string.summary_nothing_text),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The next step (pink) and "Back to Home" (quiet text), pinned at the bottom of the screen with a line above. The next
 * step is to practise the first thing to work on now ([practise] is its title), else to talk again.
 */
@Composable
internal fun SummaryButtons(
    practise: String?,
    lit: SummaryAction? = null,
    onPractise: (String) -> Unit,
    onTalkAgain: () -> Unit,
    onHome: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
            modifier =
                Modifier.padding(
                    start = Spacing.page,
                    end = Spacing.page,
                    top = Spacing.s,
                    bottom = Spacing.footer,
                ),
        ) {
            PrimaryButton(
                text = stringResource(if (practise != null) R.string.summary_practise_now else R.string.practise_again),
                onClick = { if (practise != null) onPractise(practise) else onTalkAgain() },
                modifier =
                    if (lit == SummaryAction.PractiseNext) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, PillShape)
                    } else {
                        Modifier
                    },
            )
            TextButton(onClick = onHome, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(
                    stringResource(R.string.back_to_home),
                    style = MaterialTheme.typography.labelLarge,
                    color =
                        if (lit == SummaryAction.GoHome) MaterialTheme.colorScheme.primary else Color.Unspecified,
                )
            }
        }
    }
}
