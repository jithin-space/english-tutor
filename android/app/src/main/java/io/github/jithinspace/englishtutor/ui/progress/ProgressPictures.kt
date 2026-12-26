package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Metric
import io.github.jithinspace.englishtutor.data.PlanStep
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import java.util.Locale
import kotlin.math.roundToInt
import java.time.format.TextStyle as DayTextStyle

private val BarArea = 56.dp

/** Room above the bars for the goal's number when the goal is the tallest thing (11 sp text, one line). */
private val GoalLabelRoom = 14.dp
private val BarWidth = 20.dp
private val TileBar = 24.dp
private const val MIN_BAR_SHARE = 0.18f
private const val FULL_CIRCLE = 360f
private const val START_ANGLE = -90f
private const val MAX_RING_SCALE = 1.5f
private val BigStyle = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp)
private val SmallLabel = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)
private val SmallBold = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, lineHeight = 16.sp)
private val GoalLabel = TextStyle(fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 14.sp)
private val TileTitle = TextStyle(fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 16.sp)

/** The scale of the bars: the tallest day, or the daily goal when that is more, so the goal line is never cut off. */
internal fun barTop(
    days: List<PracticeDay>,
    targetMinutes: Int? = null,
): Double {
    val tallest = days.maxOfOrNull { it.minutes } ?: 0.0
    return maxOf(tallest, targetMinutes?.toDouble() ?: 0.0).takeIf { it > 0.0 } ?: 1.0
}

/** Minutes for TalkBack: a day that was practised never reads as 0 (under half a minute counts as 1). */
internal fun spokenMinutes(minutes: Double): Int = minutes.roundToInt().coerceAtLeast(1)

/**
 * Bar heights for a week of minutes: the busiest day (or the goal, when higher) is full height, a practised day is
 * never thinner than a stub.
 */
internal fun barShares(
    days: List<PracticeDay>,
    targetMinutes: Int? = null,
): List<Float> {
    val top = barTop(days, targetMinutes)
    return days.map { day ->
        if (day.sessions <= 0) 0f else (day.minutes / top).toFloat().coerceIn(MIN_BAR_SHARE, 1f)
    }
}

/**
 * The streak as a picture: "3 days in a row" with seven bars, one for each day, as tall as the minutes talked. A small
 * ring is a day without practice, a dashed ring is today when it is not done yet.
 */
@Composable
internal fun StreakBarsCard(
    stats: PracticeStats,
    targetMinutes: Int?,
    modifier: Modifier = Modifier,
) {
    val days = stats.last7Days
    val locale = Locale.getDefault()
    val streakText =
        pluralStringResource(R.plurals.progress_streak_days, stats.currentStreakDays, stats.currentStreakDays)
    val perDay =
        days
            .filter { it.sessions > 0 }
            .joinToString(
                ", ",
            ) { "${it.date.dayOfWeek.getDisplayName(DayTextStyle.FULL, locale)} ${spokenMinutes(it.minutes)}" }
            .ifEmpty { stringResource(R.string.progress_no_practice_yet) }
    val goal = targetMinutes?.let { " " + stringResource(R.string.progress_goal_spoken, it) }.orEmpty()
    val spoken = stringResource(R.string.progress_streak_spoken, streakText, perDay) + goal
    OutlinedCard(
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = spoken },
    ) {
        Column(
            modifier =
                Modifier.padding(Spacing.m).clearAndSetSemantics {
                },
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
                Text(streakText, style = BigStyle, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    " " +
                        stringResource(
                            if (stats.currentStreakDays >
                                0
                            ) {
                                R.string.progress_in_a_row
                            } else {
                                R.string.progress_streak_none
                            },
                        ),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(bottom = 2.dp),
                )
                Text(
                    stringResource(R.string.progress_minutes_a_day),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
            val shares = barShares(days, targetMinutes)
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(top = GoalLabelRoom),
                ) {
                    days.forEachIndexed { index, day ->
                        DayBar(day, shares[index], today = index == days.lastIndex, locale = locale)
                    }
                }
                if (targetMinutes != null) {
                    GoalLine(targetMinutes, (targetMinutes / barTop(days, targetMinutes)).toFloat())
                }
            }
        }
    }
}

/**
 * The daily goal across the bars: one thin dashed line (1 dp, 4 on, 4 off) in the quiet grey, never rose or green,
 * with its number ("10 min") above the right end. Drawn over the bar area; the bars themselves start at zero.
 */
@Composable
private fun BoxScope.GoalLine(
    minutes: Int,
    share: Float,
) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.fillMaxWidth().padding(top = GoalLabelRoom).height(BarArea)) {
        val y = size.height * (1f - share.coerceIn(0f, 1f))
        drawLine(
            color,
            Offset(0f, y),
            Offset(size.width, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
        )
    }
    Text(
        stringResource(R.string.profile_minutes, minutes),
        style = GoalLabel,
        color = color,
        modifier = Modifier.align(Alignment.TopEnd).offset(y = BarArea * (1f - share.coerceIn(0f, 1f))),
    )
}

@Composable
private fun DayBar(
    day: PracticeDay,
    share: Float,
    today: Boolean,
    locale: Locale,
) {
    val letter = day.date.dayOfWeek.getDisplayName(DayTextStyle.NARROW, locale)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(BarWidth + Spacing.s)) {
        Box(Modifier.height(BarArea), contentAlignment = Alignment.BottomCenter) {
            when {
                day.sessions > 0 ->
                    Box(
                        Modifier
                            .width(BarWidth)
                            .height(BarArea * share)
                            .background(TutorTheme.colors.success, RoundedCornerShape(4.dp)),
                    )
                today -> DashedDot()
                else ->
                    Box(
                        Modifier
                            .padding(
                                bottom = 4.dp,
                            ).size(8.dp)
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    )
            }
        }
        Text(
            letter,
            style = if (today) SmallBold else SmallLabel,
            color = if (today) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DashedDot() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.padding(bottom = 3.dp).size(10.dp)) {
        val stroke = 1.5.dp.toPx()
        drawCircle(
            color,
            radius = (size.minDimension - stroke) / 2,
            style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))),
        )
    }
}

/** Three equal tiles: your share as a ring, words per answer and different words as before/now bars. */
@Composable
internal fun PictureTiles(
    share: Metric,
    words: Metric,
    different: Metric,
    modifier: Modifier = Modifier,
) {
    // The tiles are as tall as the tallest one, so large text makes all three taller together.
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = modifier.fillMaxWidth().height(IntrinsicSize.Max),
    ) {
        ShareTile(share, Modifier.weight(1f))
        BarsTile(R.string.progress_tile_words, words, Modifier.weight(1f))
        BarsTile(R.string.progress_tile_different, different, Modifier.weight(1f))
    }
}

@Composable
private fun TileCard(
    spoken: String,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    OutlinedCard(
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxHeight().semantics { contentDescription = spoken },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom,
            modifier =
                Modifier
                    .heightIn(min = TileMinHeight)
                    .fillMaxSize()
                    .padding(horizontal = Spacing.s, vertical = Spacing.m)
                    .clearAndSetSemantics {},
        ) {
            content()
        }
    }
}

/** The least height of a tile; with large text it grows, and the three tiles stay equal. */
private val TileMinHeight = 150.dp

@Composable
private fun ShareTile(
    metric: Metric,
    modifier: Modifier,
) {
    val value = metric.value?.roundToInt()
    val previous = metric.previous?.roundToInt()
    val label = stringResource(R.string.progress_tile_share)
    val spoken =
        when {
            value == null -> label
            previous == null -> stringResource(R.string.progress_share_spoken, value)
            else -> stringResource(R.string.progress_share_spoken_last, value, previous)
        }
    TileCard(spoken, modifier) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (value != null) {
                ShareRing(value)
            } else {
                Text("–", style = BigStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(label, style = TileTitle, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
        if (previous != null) {
            Text(
                stringResource(R.string.progress_tile_last_week, previous),
                style = SmallLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ShareRing(percent: Int) {
    val size: Dp = 56.dp * LocalConfiguration.current.fontScale.coerceIn(1f, MAX_RING_SCALE)
    val track = MaterialTheme.colorScheme.outlineVariant
    val arc = MaterialTheme.colorScheme.onSurface
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Canvas(Modifier.size(size)) {
            val stroke = 5.dp.toPx()
            val box = Size(this.size.width - stroke, this.size.height - stroke)
            val at = Offset(stroke / 2, stroke / 2)
            drawArc(track, 0f, FULL_CIRCLE, false, at, box, style = Stroke(stroke))
            drawArc(
                arc,
                START_ANGLE,
                FULL_CIRCLE * (percent / 100f).coerceIn(0f, 1f),
                false,
                at,
                box,
                style = Stroke(stroke, cap = StrokeCap.Butt),
            )
        }
        Text(
            "$percent%",
            style = TileTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun BarsTile(
    label: Int,
    metric: Metric,
    modifier: Modifier,
) {
    val value = metric.value?.roundToInt()
    val previous = metric.previous?.roundToInt()
    val name = stringResource(label)
    val spoken =
        when {
            value == null -> name
            previous == null -> stringResource(R.string.progress_bars_spoken, name, value)
            else -> stringResource(R.string.progress_bars_spoken_last, name, value, previous)
        }
    TileCard(spoken, modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.weight(1f),
        ) {
            if (value != null) {
                val top = maxOf(value, previous ?: 0, 1).toFloat()
                if (previous !=
                    null
                ) {
                    PairBar(previous, previous / top, stringResource(R.string.progress_before), now = false)
                }
                PairBar(value, value / top, stringResource(R.string.progress_now_bar), now = true)
            } else {
                Text("–", style = BigStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(name, style = TileTitle, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** One bar with its number above it and its word below; never a bar without its number. Bars start at zero. */
@Composable
private fun PairBar(
    value: Int,
    share: Float,
    caption: String,
    now: Boolean,
) {
    val room = 44.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value.toString(),
            style = if (now) SmallBold else SmallLabel,
            color = if (now) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.height(room), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier
                    .width(TileBar)
                    .height(room * share.coerceIn(MIN_BAR_SHARE / 2, 1f))
                    .background(
                        if (now) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                                .copy(
                                    alpha = 0.5f,
                                )
                        },
                        RoundedCornerShape(4.dp),
                    ),
            )
        }
        Text(
            caption,
            style = if (now) SmallBold else SmallLabel,
            color = if (now) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A new learner has nothing to compare with: one line says so, once (the numbers are this week's first). */
@Composable
internal fun FirstTalkLine(words: Int) {
    Text(
        stringResource(R.string.progress_first_talk, words),
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** "Your path · next": the next step with its reason and the one rose button inside the card. */
@Composable
internal fun NextStepCard(
    step: PlanStep,
    onPractise: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    stringResource(R.string.progress_path_next).uppercase(),
                    style = EyebrowStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    step.title,
                    style = RowTitleStyle.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (step.why.isNotBlank()) {
                    Text(step.why, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            PrimaryButton(stringResource(R.string.summary_practise_now), onClick = onPractise)
        }
    }
}
