package io.github.jithinspace.englishtutor.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import java.time.format.TextStyle
import java.util.Locale

private val DaySize = 24.dp

/**
 * The streak and this week's minutes, with a strip of the last seven days. Tapping the block explains what counts as
 * a practice day (#66). Without stats (offline, or an old server) only the short placeholder shows.
 */
@Composable
internal fun StreakBlock(
    stats: PracticeStats?,
    modifier: Modifier = Modifier,
) {
    var showHint by rememberSaveable { mutableStateOf(false) }
    val newLearner = stats == null || hasNoStreak(stats)
    val streak = stats?.currentStreakDays ?: 0
    val minutes = stats?.let(::weekMinutes) ?: 0
    val title =
        when {
            stats == null -> stringResource(R.string.home_streak_unknown)
            newLearner -> stringResource(R.string.home_streak_start)
            else -> pluralStringResource(R.plurals.home_streak_days, streak, streak)
        }
    val week = pluralStringResource(R.plurals.home_week_minutes, minutes, minutes)
    val hint = stringResource(R.string.home_streak_hint)
    val spokenWeek = pluralStringResource(R.plurals.home_week_minutes_spoken, minutes, minutes)
    val spoken =
        if (showHint) {
            stringResource(R.string.home_streak_spoken_hint, title, spokenWeek, hint)
        } else {
            stringResource(R.string.home_streak_spoken, title, spokenWeek)
        }
    val toggleLabel = stringResource(R.string.home_streak_how)
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = toggleLabel, role = Role.Button) { showHint = !showHint }
                    .padding(vertical = Spacing.m)
                    .semantics(mergeDescendants = true) { contentDescription = spoken },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_calendar_check),
                    contentDescription = null,
                    tint = if (newLearner) MaterialTheme.colorScheme.onSurfaceVariant else TutorTheme.colors.success,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = title,
                    style = RowTitleStyle,
                    color = if (newLearner) MaterialTheme.colorScheme.onBackground else TutorTheme.colors.success,
                    modifier = Modifier.weight(1f),
                )
                if (stats != null) {
                    Text(
                        text = week,
                        style = SecondaryStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                    )
                }
            }
            if (stats != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    stats.last7Days.forEachIndexed { index, day ->
                        DayCircle(day, today = index == stats.last7Days.lastIndex)
                    }
                }
            }
            if (newLearner && stats != null) {
                Text(
                    stringResource(R.string.home_streak_start_hint),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showHint) {
                Text(
                    hint,
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

/** A check in a filled circle when practised, an empty ring otherwise; today's ring is terracotta. */
@Composable
private fun DayCircle(
    day: PracticeDay,
    today: Boolean,
) {
    val colors = TutorTheme.colors
    val practised = day.sessions > 0
    val letter = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        // The block reads as one sentence, so the single days stay silent for TalkBack.
        modifier = Modifier.clearAndSetSemantics {},
    ) {
        val ring =
            when {
                practised -> colors.success
                today -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outline
            }
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(DaySize)
                    .background(if (practised) colors.success else Color.Transparent, CircleShape)
                    .border(BorderStroke(if (today) 2.dp else 1.dp, ring), CircleShape),
        ) {
            if (practised) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.background,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Text(letter, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
