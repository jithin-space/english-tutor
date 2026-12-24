@file:OptIn(ExperimentalLayoutApi::class)

package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.ErrorNote
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.theme.Motion
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private val RingSize = 96.dp
private val RingStroke = 10.dp
private val DotSize = 10.dp
private val Tight = 4.dp
private const val LARGE_TEXT_SCALE = 1.3f
private const val MAX_RING_SCALE = 1.5f
private val RingTextStyle = RowTitleStyle.copy(fontSize = 21.sp, lineHeight = 26.sp)
private const val START_ANGLE = -90f
private const val FULL_CIRCLE = 360f

@Composable
internal fun SpokeSection(summary: SessionSummary) {
    val percent = summary.sharePercent()
    val tutor = tutorName()
    val a11y = stringResource(R.string.summary_spoke_a11y, percent, summary.learnerWords, tutor, summary.tutorWords)
    val ring: @Composable () -> Unit = { ShareRing(summary.learnerWordShare.coerceIn(0f, 1f), percent) }
    val counts: @Composable (Modifier) -> Unit = { modifier ->
        Column(verticalArrangement = Arrangement.spacedBy(Tight), modifier = modifier) {
            Text(stringResource(R.string.summary_you_spoke, percent), style = RowTitleStyle)
            WordCount(stringResource(R.string.summary_words_you, summary.learnerWords), solid = true)
            WordCount(tutorWordsLabel(summary.tutorWords), solid = false)
        }
    }
    val semantics = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = a11y }
    if (LocalConfiguration.current.fontScale > LARGE_TEXT_SCALE) {
        // Large text: the ring sits above the counts, so the labels get the full width.
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.m), modifier = semantics) {
            ring()
            counts(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.l),
            modifier = semantics,
        ) {
            ring()
            counts(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ShareRing(
    share: Float,
    percent: Int,
) {
    val reduceMotion = rememberReduceMotion()
    val progress = remember { Animatable(if (reduceMotion) share else 0f) }
    LaunchedEffect(share, reduceMotion) {
        if (reduceMotion) progress.snapTo(share) else progress.animateTo(share, Motion.entrance())
    }
    // The ring grows with the text size, so the percentage always fits inside it.
    val ringSize = RingSize * LocalConfiguration.current.fontScale.coerceIn(1f, MAX_RING_SCALE)
    val track = TutorTheme.colors.track
    val arc = MaterialTheme.colorScheme.primary
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(ringSize)) {
        Canvas(Modifier.size(ringSize)) {
            val stroke = RingStroke.toPx()
            val inset = stroke / 2
            val box = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, FULL_CIRCLE, false, Offset(inset, inset), box, style = Stroke(stroke))
            drawArc(
                arc,
                START_ANGLE,
                FULL_CIRCLE * progress.value,
                false,
                Offset(inset, inset),
                box,
                style = Stroke(stroke, cap = StrokeCap.Butt),
            )
        }
        Text("$percent%", style = RingTextStyle, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun WordCount(
    text: String,
    solid: Boolean,
) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        // Solid or hollow, so the two lines are not told apart by colour alone.
        Box(
            Modifier
                .size(DotSize)
                .then(
                    if (solid) Modifier.background(color, CircleShape) else Modifier.border(2.dp, color, CircleShape),
                ),
        )
        Text(text, style = SecondaryStyle, color = color)
    }
}

@Composable
internal fun StreakRow(
    days: Int,
    practisedToday: Boolean,
) {
    val success = TutorTheme.colors.success
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val title =
        when {
            days > 0 -> stringResource(R.string.summary_streak_days, days)
            practisedToday -> stringResource(R.string.summary_streak_start)
            else -> stringResource(R.string.summary_streak_none)
        }
    // "Practised today" repeats the title when a new streak starts today, so it is left out then.
    val showToday = !(days == 0 && practisedToday)
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        FlowRow(
            verticalArrangement = Arrangement.spacedBy(Tight),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(vertical = Spacing.s)
                    .semantics(mergeDescendants = true) {},
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Icon(
                    painterResource(R.drawable.ic_calendar_check),
                    null,
                    tint = success,
                    modifier = Modifier.size(22.dp),
                )
                Text(title, style = RowTitleStyle, color = if (days > 0) success else muted)
            }
            if (showToday) TodayMark(practisedToday, success, muted)
        }
    }
}

@Composable
private fun TodayMark(
    practisedToday: Boolean,
    success: Color,
    muted: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (practisedToday) {
            Icon(painterResource(R.drawable.ic_check), null, tint = success, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.summary_practised_today), style = SecondaryStyle, color = success)
        } else {
            Box(Modifier.size(DotSize).border(2.dp, muted, CircleShape))
            Text(stringResource(R.string.summary_not_yet_today), style = SecondaryStyle, color = muted)
        }
    }
}

@Composable
internal fun StrengthChips(
    strengths: List<String>,
    hidden: Int,
    onShowAll: () -> Unit,
) {
    val color = TutorTheme.colors.success
    // Plain rows, not pills: nothing here can be pressed, so nothing looks like a button.
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        strengths.forEach { text ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    null,
                    tint = color,
                    modifier = Modifier.padding(top = 2.dp).size(20.dp),
                )
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        if (hidden > 0) {
            EdgeTextButton(onClick = onShowAll) {
                Text(stringResource(R.string.summary_more_chips, hidden))
            }
        }
    }
}

@Composable
internal fun ErrorItem(note: ErrorNote) {
    val diff = remember(note) { wordDiff(note.example, note.fix) }
    val a11y = stringResource(R.string.summary_error_a11y, note.pattern, note.example, note.fix)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
            modifier = Modifier.padding(vertical = Spacing.m).clearAndSetSemantics { contentDescription = a11y },
        ) {
            Text(note.pattern, style = RowTitleStyle, color = MaterialTheme.colorScheme.onBackground)
            SaidLine(stringResource(R.string.summary_you_said), diff.said, better = false)
            SaidLine(stringResource(R.string.summary_better), diff.better, better = true)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun SaidLine(
    label: String,
    words: List<DiffWord>,
    better: Boolean,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        Text(label, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            highlighted(words, better, ink, soft),
            style = SecondaryStyle.copy(fontSize = RowTitleStyle.fontSize),
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

private fun highlighted(
    words: List<DiffWord>,
    better: Boolean,
    ink: Color,
    soft: Color,
): AnnotatedString =
    buildAnnotatedString {
        words.forEachIndexed { index, word ->
            if (index > 0) append(" ")
            val style =
                when {
                    !word.changed -> null
                    better ->
                        SpanStyle(
                            color = ink,
                            fontWeight = FontWeight.ExtraBold,
                            textDecoration = TextDecoration.Underline,
                        )
                    else -> SpanStyle(color = soft, textDecoration = TextDecoration.LineThrough)
                }
            if (style == null) append(word.text) else withStyle(style) { append(word.text) }
        }
    }

@Composable
internal fun FocusCard(
    title: String,
    tip: String,
    why: String = "",
    example: String = "",
) {
    // A rose rule at the left, no box: this app has no cards.
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).semantics(mergeDescendants = true) {},
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(vertical = 2.dp)) {
            Text(title, style = RowTitleStyle, color = MaterialTheme.colorScheme.onBackground)
            if (tip != title) Text(tip, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (why.isNotBlank()) Text(why, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (example.isNotBlank()) {
                Text(
                    stringResource(R.string.summary_focus_example, example),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
