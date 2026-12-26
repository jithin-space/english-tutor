package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import java.util.Locale
import java.time.format.TextStyle as DayTextStyle

private val Circle = 32.dp

/**
 * "Your streak" (Arjun, 26 Dec), at the top of Progress: the streak in big type with the best one on the right, seven
 * circles (day letter above; done = green with a tick, today = a bright ring, the other days an empty ring) and one
 * line with the days practised this week. The streak counts up to yesterday until today is practised.
 */
@Composable
internal fun StreakCard(
    streak: Int,
    best: Int,
    practisedDays: Int,
    days: List<PracticeDay>,
    modifier: Modifier = Modifier,
) {
    val streakText = pluralStringResource(R.plurals.progress_streak_days, streak, streak)
    val bestText = pluralStringResource(R.plurals.progress_streak_best, best, best)
    val weekText = stringResource(R.string.progress_streak_week, practisedDays)
    val description = stringResource(R.string.progress_streak_description, streakText, bestText)
    OutlinedCard(
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.padding(Spacing.m),
        ) {
            // The numbers read as one sentence; the seven days keep their own descriptions below.
            Column(modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
                Text(
                    stringResource(R.string.progress_streak_eyebrow).uppercase(),
                    style = EyebrowStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Spacing.m).semantics { heading() },
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(streakText, style = StreakStyle, modifier = Modifier.weight(1f))
                    Text(bestText, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    stringResource(if (streak > 0) R.string.progress_streak_row else R.string.progress_streak_zero),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                days.forEachIndexed { index, day -> DayCircle(day, today = index == days.lastIndex) }
            }
            Text(weekText, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val StreakStyle = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp)

@Composable
private fun DayCircle(
    day: PracticeDay,
    today: Boolean,
) {
    val letter = day.date.dayOfWeek.getDisplayName(DayTextStyle.NARROW, Locale.getDefault())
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
                        } else if (today) {
                            it.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        } else {
                            it.border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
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
