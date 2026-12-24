package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Metric
import io.github.jithinspace.englishtutor.data.Progress
import io.github.jithinspace.englishtutor.ui.components.AppSheet
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import kotlin.math.abs
import kotlin.math.roundToInt

/** Changes smaller than this count as "about the same". */
private const val STEADY_DELTA = 0.5

/** The change from last week as a whole number; 0 = about the same; null = the weeks cannot be compared. */
internal fun signedChange(delta: Double?): Int? =
    when {
        delta == null -> null
        abs(delta) < STEADY_DELTA -> 0
        else -> delta.roundToInt()
    }

/** The trend in words: an arrow is never alone. Null when this week cannot be compared with last. */
@Composable
internal fun trendWords(
    kind: MetricKind,
    metric: Metric,
): String? {
    val change = signedChange(metric.delta) ?: return null
    return when {
        change == 0 -> stringResource(R.string.metric_trend_same)
        kind.inPoints && change > 0 -> stringResource(R.string.metric_trend_up_points, change)
        kind.inPoints -> stringResource(R.string.metric_trend_down_points, -change)
        change > 0 -> stringResource(R.string.metric_trend_up, change)
        else -> stringResource(R.string.metric_trend_down, -change)
    }
}

@Composable
internal fun NowSection(progress: Progress) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Eyebrow(stringResource(R.string.progress_now))
        MetricKind.entries.forEach { kind ->
            MetricCard(kind, kind.of(progress), onClick = { open = kind.name })
        }
    }
    MetricKind.entries.firstOrNull { it.name == open }?.let { kind ->
        MetricSheet(kind, kind.of(progress), onDismiss = { open = null })
    }
}

@Composable
private fun MetricCard(
    kind: MetricKind,
    metric: Metric,
    onClick: () -> Unit,
) {
    val label = stringResource(kind.label)
    val value = metric.value?.roundToInt()
    val trend =
        if (value ==
            null
        ) {
            null
        } else {
            trendWords(kind, metric) ?: stringResource(R.string.metric_not_enough_words)
        }
    val unit = stringResource(kind.unit)
    val line = trend ?: metric.need?.let { stringResource(R.string.metric_need, it) }
    val spoken = listOfNotNull(label, value?.let { "$it $unit" }, line).joinToString(". ")
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.padding(Spacing.l),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (value == null) stringResource(R.string.metric_none) else "$value $unit",
                    style = RowTitleStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                line?.let { Text(it, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (metric.series.any { it != null }) MiniBars(metric.series)
        }
    }
}

private const val MINI_HEIGHT_DP = 36

/** Seven small bars, oldest first; a day without data is a thin dot. Decoration: the words say it all. */
@Composable
private fun MiniBars(series: List<Double?>) {
    val most = (series.filterNotNull().maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(MINI_HEIGHT_DP.dp),
    ) {
        series.forEachIndexed { index, value ->
            // A day with no data is a gap, never a bar of zero.
            if (value == null) {
                Spacer(Modifier.width(5.dp))
            } else {
                val color =
                    if (index == series.lastIndex) MaterialTheme.colorScheme.onSurface else TutorTheme.colors.barMuted
                Box(
                    Modifier
                        .width(5.dp)
                        .height((3 + (MINI_HEIGHT_DP - 3) * (value / most).toFloat()).dp)
                        .background(color, RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)),
                )
            }
        }
    }
}

/** A measure's own page: what it means, how it is measured, and what the tutor says about it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetricSheet(
    kind: MetricKind,
    metric: Metric,
    onDismiss: () -> Unit,
) {
    AppSheet(onDismiss) {
        Column(
            modifier =
                Modifier
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.page)
                    .padding(bottom = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(
                stringResource(kind.label),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            trendWords(kind, metric)?.let { Text(it, style = RowTitleStyle) }
            SheetBlock(R.string.metric_what, stringResource(kind.meaning))
            SheetBlock(R.string.metric_how, stringResource(kind.how))
            SheetBlock(R.string.metric_maya_says, stringResource(kind.maya, tutorName()))
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.plan_close), fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun SheetBlock(
    title: Int,
    text: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
