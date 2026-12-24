package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import java.time.format.TextStyle
import java.util.Locale

private val Circle = 32.dp

/**
 * "This week" (progress spec v4): seven circles, one per day, with the day letter above. A day with a session is a
 * filled circle with a tick (green means done); a day without one is an empty ring. Under them: days practised and
 * the best streak, in one line.
 */
@Composable
internal fun WeekCircles(
    days: List<PracticeDay>,
    practisedDays: Int,
    bestStreak: Int,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.padding(Spacing.l)) {
            Text(stringResource(R.string.progress_this_week), style = RowTitleStyle)
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                days.forEach { DayCircle(it) }
            }
            Text(
                pluralStringResource(R.plurals.progress_week_line, bestStreak, practisedDays, bestStreak),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DayCircle(day: PracticeDay) {
    val letter = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
    val description = pluralStringResource(R.plurals.progress_bar_description, day.sessions, letter, day.sessions)
    val done = day.sessions > 0
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Text(
            letter,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(Circle)
                    .let {
                        if (done) {
                            it.background(TutorTheme.colors.success, CircleShape)
                        } else {
                            it.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        }
                    },
        ) {
            if (done) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.background,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
