package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Direction
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.guide.PageVoicePill
import io.github.jithinspace.englishtutor.ui.guide.SilenceWhileScrolling
import io.github.jithinspace.englishtutor.ui.plan.PlanUiState
import io.github.jithinspace.englishtutor.ui.plan.PlanViewModel
import io.github.jithinspace.englishtutor.ui.tabs.AvatarButton
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ProgressScreen(
    onOpenSettings: () -> Unit,
    onOpenPast: () -> Unit = {},
    onPractise: () -> Unit = {},
    onOpenLateSummary: () -> Unit = {},
    viewModel: ProgressViewModel = hiltViewModel(),
    planViewModel: PlanViewModel = hiltViewModel(),
    lateViewModel: LateSummaryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val plan by planViewModel.state.collectAsStateWithLifecycle()
    val next = if (state.stats?.progress != null && !state.isFirstDay) nextStep(plan) else null
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
        planViewModel.load()
        lateViewModel.check()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { lateViewModel.stop() }
    val late by lateViewModel.state.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    SilenceWhileScrolling(scroll)
    // The pinned button's real height (with its margins), so the last card clears it at any text size.
    var barHeightPx by remember { mutableIntStateOf(0) }
    val barHeight = with(LocalDensity.current) { barHeightPx.toDp() }
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .verticalScroll(scroll)
                    .padding(horizontal = Spacing.page),
        ) {
            // The title and the avatar share a row, so the title is not pushed down by a row of its own.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.s),
            ) {
                Text(
                    stringResource(R.string.tab_progress),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f).semantics { heading() }.entrance(0),
                )
                PageVoicePill("progress", progressLine(state.stats))
                AvatarButton(onClick = onOpenSettings)
            }
            Spacer(Modifier.height(Spacing.l))
            if (late != LateState.None) {
                LateSummaryCard(
                    late,
                    onRead = onOpenLateSummary,
                    onRetry = lateViewModel::retry,
                    onDismiss = lateViewModel::done,
                )
                Spacer(Modifier.height(Spacing.l))
            }
            val stats = state.stats
            when {
                stats == null && state.loading -> Loading()
                stats == null && !state.loaded -> Unit
                stats == null -> LoadFailed(onRetry = viewModel::refresh)
                state.isFirstDay -> Message(R.string.progress_first_day)
                else -> {
                    ProgressBody(stats, plan)
                    Spacer(Modifier.height(Spacing.l))
                    PastConversationsRow(onOpenPast)
                }
            }
            // Clear of the pinned button, so the last card is never hidden behind it.
            Spacer(Modifier.height(if (next != null) barHeight + Spacing.l else Spacing.xl))
        }
        next?.let {
            PrimaryButton(
                stringResource(R.string.path_practise, it.title),
                onClick = onPractise,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { size -> barHeightPx = size.height }
                        .padding(start = Spacing.page, end = Spacing.page, top = Spacing.m, bottom = Spacing.footer),
            )
        }
    }
}

@Composable
private fun Loading() {
    val label = stringResource(R.string.progress_loading)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(Spacing.l),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(label, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LoadFailed(onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Message(R.string.progress_unavailable)
        EdgeTextButton(onClick = onRetry) {
            Text(stringResource(R.string.retry))
        }
    }
}

@Composable
private fun Message(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ProgressBody(
    stats: PracticeStats,
    plan: PlanUiState,
) {
    val progress = stats.progress
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
        // An older server has no progress block: the page then keeps its simple look.
        if (progress != null) {
            progress.startingPoint?.takeIf { stats.totalSessions <= NEW_LEARNER_TALKS }?.let {
                StartingPointCard(it)
            }
            NowSection(progress)
            FillersLine(progress.fillers.direction)
            NoticedSection(progress)
            UnlocksSection(progress)
            PathSection(plan)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.entrance(1)) {
            Eyebrow(stringResource(R.string.progress_this_week))
            Text(
                pluralStringResource(R.plurals.progress_days_of_7, stats.practiceDaysLast7, stats.practiceDaysLast7),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            WeekBars(stats.last7Days)
            WordsWeekLine()
        }
        Column(modifier = Modifier.entrance(2)) {
            Eyebrow(stringResource(R.string.progress_numbers))
            Spacer(Modifier.height(Spacing.s))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            StatRow(
                R.string.progress_streak,
                stats.currentStreakDays,
                TutorTheme.colors.success,
                spoken =
                    pluralStringResource(
                        R.plurals.progress_streak_spoken,
                        stats.currentStreakDays,
                        stats.currentStreakDays,
                    ),
            )
            StatRow(R.string.progress_sessions, stats.totalSessions)
            if (progress != null) StatRow(R.string.progress_best_streak_label, stats.longestStreakDays)
        }
        val fillers = trendOf(stats.lastWeek.fillersPer100, stats.thisWeek.fillersPer100)
        val restarts = trendOf(stats.lastWeek.restartsPer100, stats.thisWeek.restartsPer100)
        // Nothing to show until at least one of the two has a result; the new page says it as one line instead.
        if (progress == null && (fillers != Trend.Unknown || restarts != Trend.Unknown)) {
            Column(modifier = Modifier.entrance(3)) {
                Eyebrow(stringResource(R.string.progress_speaking))
                Spacer(Modifier.height(Spacing.s))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TrendRow(R.string.progress_fillers, fillers)
                TrendRow(R.string.progress_restarts, restarts)
            }
        }
    }
}

/** Fillers and restarts only as a direction in words, never as a number: speech recognition may drop them. */
@Composable
private fun FillersLine(direction: Direction?) {
    val text =
        when (direction) {
            Direction.Down -> R.string.progress_fillers_down
            Direction.Steady -> R.string.progress_fillers_steady
            Direction.Up -> R.string.progress_fillers_up
            null -> return
        }
    Text(stringResource(text), style = RowTitleStyle, color = MaterialTheme.colorScheme.onSurface)
}

/** The one sentence Lily says on Progress: the first trend that moved up, else the days practised. */
@Composable
private fun progressLine(stats: PracticeStats?): String? {
    if (stats == null || stats.totalSessions == 0) return null
    val progress = stats.progress
    return when {
        (progress?.wordsPerAnswer?.delta ?: 0.0) > 0.0 -> stringResource(R.string.voice_progress_longer)
        (progress?.talkingShare?.delta ?: 0.0) > 0.0 -> stringResource(R.string.voice_progress_more)
        else ->
            pluralStringResource(
                R.plurals.voice_progress_days,
                stats.practiceDaysLast7,
                stats.practiceDaysLast7,
            )
    }
}

/** After this many talks the starting-point card goes away. */
private const val NEW_LEARNER_TALKS = 3

@Composable
internal fun Eyebrow(text: String) {
    Text(
        text.uppercase(),
        style = EyebrowStyle,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}

private const val BAR_AREA_DP = 96

/** Sessions per day for the last seven days: muted bars, today in accent, day letters under them. */
@Composable
private fun WeekBars(days: List<PracticeDay>) {
    val most = (days.maxOfOrNull { it.sessions } ?: 0).coerceAtLeast(1)
    val colors = TutorTheme.colors
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.fillMaxWidth(),
    ) {
        days.forEachIndexed { index, day ->
            val letter = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
            val sessions = day.sessions
            val description = pluralStringResource(R.plurals.progress_bar_description, sessions, letter, sessions)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
            ) {
                Box(modifier = Modifier.height(BAR_AREA_DP.dp), contentAlignment = Alignment.BottomCenter) {
                    val share = day.sessions.toFloat() / most
                    Box(
                        modifier =
                            Modifier
                                .width(24.dp)
                                .height((4 + (BAR_AREA_DP - 4) * share).dp)
                                .background(
                                    if (index ==
                                        days.lastIndex
                                    ) {
                                        MaterialTheme.colorScheme.onBackground
                                    } else {
                                        colors.barMuted
                                    },
                                    RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
                                ),
                    )
                }
                Text(
                    letter,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

@Composable
private fun StatRow(
    label: Int,
    value: Int,
    valueColor: Color = MaterialTheme.colorScheme.onBackground,
    spoken: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth().padding(vertical = Spacing.m).semantics(mergeDescendants = true) {
                spoken?.let { contentDescription = it }
            },
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Text(value.toString(), style = RowTitleStyle, color = valueColor)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** The trend is always in words, never only a colour or an arrow. */
@Composable
private fun TrendRow(
    label: Int,
    trend: Trend,
) {
    val (text, color) =
        when (trend) {
            Trend.Better -> R.string.trend_better to TutorTheme.colors.success
            Trend.Steady -> R.string.trend_steady to MaterialTheme.colorScheme.onSurfaceVariant
            Trend.Worse -> R.string.trend_worse to MaterialTheme.colorScheme.onSurfaceVariant
            Trend.Unknown -> R.string.trend_unknown to MaterialTheme.colorScheme.onSurfaceVariant
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.m),
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Text(stringResource(text), style = RowTitleStyle, color = color)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** The way to Past conversations (#304) from Progress: one quiet row. */
@Composable
private fun PastConversationsRow(onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.m),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.past_title), style = RowTitleStyle)
                Text(
                    stringResource(R.string.progress_past_hint),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(painterResource(R.drawable.ic_caret_right), contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}
