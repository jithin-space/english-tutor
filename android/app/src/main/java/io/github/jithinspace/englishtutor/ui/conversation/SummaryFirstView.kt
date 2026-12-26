package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.ui.theme.SchibstedGrotesk
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import androidx.compose.ui.text.TextStyle as ComposeTextStyle

private val TopBlock = 44.dp
private val RingStroke = 4.dp
private const val MAX_RING_SCALE = 1.5f
private const val RING_DASH = 8f
private const val START_ANGLE = -90f
private const val FULL_CIRCLE = 360f
private const val SECONDS = 60
private const val MAX_PRACTISE_ROWS = 2
private val FigureStyle =
    ComposeTextStyle(
        fontFamily = SchibstedGrotesk,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
    )
private val CellLabelStyle =
    ComposeTextStyle(
        fontFamily = SchibstedGrotesk,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 16.sp,
    )
private val RingPercentStyle =
    ComposeTextStyle(
        fontFamily = SchibstedGrotesk,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
    )
private val PractiseTitleStyle =
    ComposeTextStyle(fontFamily = SchibstedGrotesk, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp)
private val PractiseReasonStyle =
    ComposeTextStyle(
        fontFamily = SchibstedGrotesk,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )

/** The time of the talk as m:ss, like 4:52; from the whole minutes when the exact time is not known. */
internal fun talkTime(
    elapsedMillis: Long?,
    minutes: Int,
): String {
    val seconds = if (elapsedMillis != null) (elapsedMillis / 1_000L).toInt().coerceAtLeast(0) else minutes * SECONDS
    return "${seconds / SECONDS}:${(seconds % SECONDS).toString().padStart(2, '0')}"
}

/**
 * The numbers card: practice time, words you said, and your share of the talking as a ring with the percent inside.
 * Every cell has a fixed top block and its label below, so the three labels line up. Without a word count (a resumed
 * talk) there are two cells.
 */
@Composable
internal fun NumbersCard(
    summary: SessionSummary,
    time: String,
    words: Int? = summary.learnerWords.takeIf { it > 0 },
) {
    val percent = summary.sharePercent()
    val tutor = tutorName()
    val a11y = stringResource(R.string.summary_spoke_a11y, percent, summary.learnerWords, tutor, summary.tutorWords)
    SummaryCard(Modifier.clearAndSetSemantics { contentDescription = a11y }) {
        FiguresRow(time, words) { ShareRing(summary.learnerWordShare, percent) }
    }
}

/**
 * The cells of the numbers card, the same on the page that waits for the summary and on the Summary itself: time, the
 * words the learner said (left out when the app cannot count them) and the ring slot.
 */
@Composable
internal fun FiguresRow(
    time: String,
    words: Int?,
    ring: @Composable () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Cell(R.string.summary_cell_time, Modifier.weight(1f)) { Figure(time) }
        if (words != null) {
            Cell(R.string.summary_cell_words, Modifier.weight(1f)) { Figure(words.toString()) }
        }
        Cell(R.string.summary_cell_share, Modifier.weight(1f), ring)
    }
}

/** The ring before the summary exists: a dashed empty ring with "…" inside, which the Summary fills in. */
@Composable
internal fun PendingRing() {
    val size = TopBlock * LocalConfiguration.current.fontScale.coerceIn(1f, MAX_RING_SCALE)
    val track = MaterialTheme.colorScheme.outline
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Canvas(Modifier.size(size)) {
            val stroke = RingStroke.toPx()
            val box = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                track,
                0f,
                FULL_CIRCLE,
                false,
                Offset(stroke / 2, stroke / 2),
                box,
                style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(RING_DASH, RING_DASH))),
            )
        }
        Text("…", style = RingPercentStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Cell(
    label: Int,
    modifier: Modifier,
    top: @Composable () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Box(Modifier.heightIn(min = TopBlock), contentAlignment = Alignment.Center) { top() }
        Spacer(Modifier.height(Spacing.s))
        Text(
            stringResource(label),
            style = CellLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Figure(text: String) {
    Text(text, style = FigureStyle.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurface)
}

/** 44 dp, onSurface arc on a divider-coloured track, the whole percent inside: it reads without colour. */
@Composable
private fun ShareRing(
    share: Float,
    percent: Int,
) {
    val size = TopBlock * LocalConfiguration.current.fontScale.coerceIn(1f, MAX_RING_SCALE)
    val track = MaterialTheme.colorScheme.outlineVariant
    val arc = MaterialTheme.colorScheme.onSurface
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Canvas(Modifier.size(size)) {
            val stroke = RingStroke.toPx()
            val box = Size(this.size.width - stroke, this.size.height - stroke)
            val at = Offset(stroke / 2, stroke / 2)
            drawArc(track, 0f, FULL_CIRCLE, false, at, box, style = Stroke(stroke))
            drawArc(
                arc,
                START_ANGLE,
                FULL_CIRCLE * share.coerceIn(0f, 1f),
                false,
                at,
                box,
                style = Stroke(stroke, cap = StrokeCap.Butt),
            )
        }
        Text("$percent%", style = RingPercentStyle, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * "Practise next": one or two plain rows (it is not a choice: "Practise this now" always starts with the first).
 * Title, then the reason in smaller type.
 */
@Composable
internal fun PractiseNextRows(summary: SessionSummary) {
    if (summary.focusNext.isEmpty()) return
    Column {
        SectionEyebrow(stringResource(R.string.summary_practise_next))
        Spacer(Modifier.height(Spacing.s))
        summary.focusNext.take(MAX_PRACTISE_ROWS).forEachIndexed { index, tip ->
            val title = summary.focusTitles.getOrNull(index)?.takeIf { it.isNotBlank() } ?: shortTitle(tip)
            val reason = focusWhy(summary, index).ifBlank { tip.takeIf { it != title }.orEmpty() }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                verticalArrangement = Arrangement.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = 52.dp,
                        ).padding(vertical = Spacing.s)
                        .semantics(mergeDescendants = true) {
                        },
            ) {
                Text(title, style = PractiseTitleStyle, color = MaterialTheme.colorScheme.onBackground)
                if (reason.isNotBlank()) {
                    Text(reason, style = PractiseReasonStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** The one "See details" row: what is behind it opens in place. */
@Composable
internal fun DetailsRow(
    open: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onToggle),
    ) {
        Text(
            stringResource(if (open) R.string.summary_hide_details else R.string.summary_see_details),
            style = SecondaryStyle.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painterResource(if (open) R.drawable.ic_caret_up else R.drawable.ic_caret_down),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** The text line behind the ring: "You 62% . Maya 38%". */
@Composable
internal fun ShareLine(summary: SessionSummary) {
    val percent = summary.sharePercent()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        SectionEyebrow(stringResource(R.string.summary_talking_title))
        Text(
            stringResource(R.string.summary_share_line, percent, tutorName(), 100 - percent),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
