package io.github.jithinspace.englishtutor.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.FocusArea
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.Motion
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HomeScreen(
    onStartSession: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Home stays on the back stack during a session, so reload the streak when we come back to it.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // The body scrolls (large text); the tab bar below it stays fixed.
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.page),
    ) {
        Spacer(Modifier.height(Spacing.xl))
        Greeting(Modifier.entrance(0))
        state.connectedHost?.let { host ->
            Spacer(Modifier.height(Spacing.s))
            ConnectedNotice(host, onDismiss = viewModel::dismissNotice)
        }
        Spacer(Modifier.height(Spacing.l))
        WeekStrip(state.stats, Modifier.entrance(1))
        Spacer(Modifier.height(Spacing.xl))
        NextStep(
            configured = state.isConfigured,
            onStart = onStartSession,
            onOpenSettings = onOpenSettings,
            modifier = Modifier.entrance(2),
        )
        Spacer(Modifier.height(Spacing.xl))
        FocusAreas(
            areas = state.focusAreas,
            openArea = state.openArea,
            onToggle = viewModel::toggleArea,
            modifier = Modifier.entrance(3),
        )
        Spacer(Modifier.height(Spacing.xl))
    }
}

@Composable
private fun Greeting(modifier: Modifier = Modifier) {
    val tutor = stringResource(R.string.default_tutor_name)
    // Read the clock again on every resume: the app can stay in memory overnight, and nothing else
    // would make this text recompose, so it would keep last evening's greeting.
    var hour by remember { mutableIntStateOf(LocalTime.now().hour) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hour = LocalTime.now().hour }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Text(
            text = stringResource(greetingRes(hour)),
            style = DisplayStyle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Monogram(tutor)
    }
}

/** The tutor's initial in a quiet circle. Decorative: the name is spoken elsewhere. */
@Composable
private fun Monogram(name: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(48.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                .clearAndSetSemantics {},
    ) {
        Text(
            text = name.take(1).uppercase(),
            style = RowTitleStyle,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun WeekStrip(
    stats: PracticeStats?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        val streak = stats?.currentStreakDays ?: 0
        val summary =
            if (stats == null) {
                stringResource(R.string.home_streak_unknown)
            } else if (streak == 0) {
                stringResource(R.string.home_streak_none)
            } else {
                pluralStringResource(R.plurals.home_streak_days, streak, streak)
            }
        Text(
            text = summary,
            style = RowTitleStyle,
            color = if (streak > 0) TutorTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (stats != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                stats.last7Days.forEachIndexed { index, day ->
                    DayDot(
                        letter = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        practised = day.sessions > 0,
                        today = index == stats.last7Days.lastIndex,
                    )
                }
            }
        }
    }
}

/** Filled green when practised, an outline for today, otherwise a plain track. State is also in the text. */
@Composable
private fun DayDot(
    letter: String,
    practised: Boolean,
    today: Boolean,
) {
    val colors = TutorTheme.colors
    val description =
        stringResource(if (practised) R.string.home_day_practised else R.string.home_day_not_practised, letter)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Box(
            modifier =
                Modifier
                    .size(32.dp)
                    .background(if (practised) colors.success else colors.track, CircleShape)
                    .then(
                        if (today) {
                            Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface), CircleShape)
                        } else {
                            Modifier
                        },
                    ),
        )
        Text(letter, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NextStep(
    configured: Boolean,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Eyebrow(stringResource(R.string.home_next_step))
        Text(
            text =
                stringResource(
                    if (configured) R.string.home_next_step_text else R.string.not_configured,
                    stringResource(R.string.default_tutor_name),
                ),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        PrimaryButton(
            text = stringResource(if (configured) R.string.start_session else R.string.open_settings),
            onClick = if (configured) onStart else onOpenSettings,
        )
    }
}

@Composable
private fun Eyebrow(text: String) {
    Text(
        text = text.uppercase(),
        style = EyebrowStyle,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun FocusAreas(
    areas: List<FocusArea>,
    openArea: Int?,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Eyebrow(stringResource(R.string.home_focus_areas))
        Spacer(Modifier.height(Spacing.s))
        if (areas.isEmpty()) {
            Text(
                text = stringResource(R.string.home_focus_empty),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = Spacing.m),
            )
        } else {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            areas.forEachIndexed { index, area ->
                FocusRow(area, expanded = openArea == index, onClick = { onToggle(index) })
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@Composable
private fun FocusRow(
    area: FocusArea,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val hasDetail = area.example.isNotBlank() || area.fix.isNotBlank()
    val reduceMotion = rememberReduceMotion()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(enabled = hasDetail, role = Role.Button, onClick = onClick)
                    .padding(vertical = Spacing.s),
        ) {
            Text(
                text = area.title,
                style = RowTitleStyle,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (hasDetail) {
                Icon(
                    painter = painterResource(if (expanded) R.drawable.ic_caret_up else R.drawable.ic_caret_down),
                    contentDescription =
                        stringResource(if (expanded) R.string.home_collapse else R.string.home_expand),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = Spacing.m).size(24.dp),
                )
            }
        }
        AnimatedVisibility(
            visible = expanded && hasDetail,
            enter =
                if (reduceMotion) {
                    expandVertically(snap()) + fadeIn(snap())
                } else {
                    expandVertically(Motion.accordion()) + fadeIn(Motion.accordion())
                },
            exit =
                if (reduceMotion) {
                    shrinkVertically(snap()) + fadeOut(snap())
                } else {
                    shrinkVertically(Motion.accordion()) + fadeOut(Motion.accordion())
                },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
                modifier = Modifier.padding(bottom = Spacing.m),
            ) {
                if (area.example.isNotBlank()) {
                    Text(
                        stringResource(R.string.home_focus_example, area.example),
                        style = SecondaryStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (area.fix.isNotBlank()) {
                    Text(
                        stringResource(R.string.home_focus_fix, area.fix),
                        style = SecondaryStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/** "Connected to host", shown for 3 seconds after Settings saved a working connection. Tap to dismiss. */
@Composable
private fun ConnectedNotice(
    host: String,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(host) {
        delay(NOTICE_SHOWN_MS)
        onDismiss()
    }
    Text(
        text = stringResource(R.string.home_connected_to, host),
        style = SecondaryStyle,
        color = TutorTheme.colors.success,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onDismiss)
                .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private const val NOTICE_SHOWN_MS = 3_000L
