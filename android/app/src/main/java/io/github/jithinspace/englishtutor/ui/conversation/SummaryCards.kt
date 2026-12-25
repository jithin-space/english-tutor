package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.guide.SoundButton
import io.github.jithinspace.englishtutor.ui.guide.soundBelowTitle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SchibstedGrotesk
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.ui.text.TextStyle as ComposeTextStyle

private val FACE = 56.dp
private val BAR_HEIGHT = 16.dp
private val DAY_DOT = 32.dp
private const val LARGE_TEXT = 1.3f
private const val MIN_WEIGHT = 0.001f

/**
 * The top of the Summary: one row with the tutor's face, "SESSION DONE" and the Sound button, then what the tutor says
 * about the talk across the full width, the first sentence in bold and the rest softer. At large text the face is
 * dropped so the words keep their room.
 */
@Composable
internal fun SummaryHeader(
    text: String,
    modifier: Modifier = Modifier,
    voiceLines: List<String> = emptyList(),
) {
    val (first, rest) = firstSentence(text)
    val below = soundBelowTitle()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (LocalConfiguration.current.fontScale <= LARGE_TEXT) LilyFace(FACE, animate = false)
            Text(
                stringResource(R.string.summary_done_eyebrow).uppercase(),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            // The page reads its own lines; the button shows the state and switches it on a tap.
            if (!below) SoundButton("summary", voiceLines, ownsReading = true)
        }
        if (below) SoundButton("summary", voiceLines, ownsReading = true)
        Text(
            text = first,
            style = FirstSentenceStyle,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (rest.isNotEmpty()) {
            Text(
                text = rest,
                style = RestSentenceStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val FirstSentenceStyle =
    ComposeTextStyle(
        fontFamily = SchibstedGrotesk,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        lineHeight = 30.sp,
    )
private val RestSentenceStyle =
    ComposeTextStyle(
        fontFamily = SchibstedGrotesk,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        lineHeight = 26.sp,
    )

/** Splits "Nice work. You spoke clearly." into the first sentence and the rest (empty when there is one sentence). */
internal fun firstSentence(text: String): Pair<String, String> {
    val trimmed = text.trim()
    val end = Regex("[.!?](\\s|$)").find(trimmed)?.range?.first ?: return trimmed to ""
    return trimmed.substring(0, end + 1) to trimmed.substring(end + 1).trim()
}

@Composable
private fun SummaryCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            content()
        }
    }
}

/** "Who did the talking": one bar, the learner's share in the accent colour, with each side's words. */
@Composable
internal fun TalkingCard(
    summary: SessionSummary,
    minutes: Int,
) {
    val percent = summary.sharePercent()
    val tutor = tutorName()
    val a11y = stringResource(R.string.summary_spoke_a11y, percent, summary.learnerWords, tutor, summary.tutorWords)
    SummaryCard(Modifier.clearAndSetSemantics { contentDescription = a11y }) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.summary_talking_title),
                style = RowTitleStyle,
                modifier = Modifier.weight(1f),
            )
            Text(
                pluralStringResource(R.plurals.summary_minutes, minutes, minutes),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ShareBar(summary.learnerWordShare.coerceIn(0f, 1f))
        Row(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.summary_you_pct, percent),
                    style = RowTitleStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                WordsLine(summary.learnerWords)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.summary_tutor_pct, tutor, 100 - percent), style = RowTitleStyle)
                WordsLine(summary.tutorWords)
            }
        }
    }
}

@Composable
private fun WordsLine(words: Int) {
    Text(
        pluralStringResource(R.plurals.summary_words_count, words, words),
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ShareBar(share: Float) {
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(BAR_HEIGHT)
                .clip(shape)
                .background(MaterialTheme.colorScheme.outlineVariant),
    ) {
        if (share >
            0f
        ) {
            Box(
                Modifier
                    .weight(
                        share.coerceAtLeast(MIN_WEIGHT),
                    ).height(BAR_HEIGHT)
                    .background(MaterialTheme.colorScheme.onSurface),
            )
        }
        if (share < 1f) Box(Modifier.weight((1f - share).coerceAtLeast(MIN_WEIGHT)).height(BAR_HEIGHT))
    }
}

/**
 * "This week": the last seven days, a tick for each day with a session. The line under it never says 0: today counts
 * after three spoken answers, until then it says how to make it count.
 */
@Composable
internal fun WeekCard(
    days: List<PracticeDay>,
    streak: Int,
    practisedToday: Boolean,
) {
    val locale = Locale.getDefault()
    SummaryCard {
        Text(stringResource(R.string.summary_week_title), style = RowTitleStyle)
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            days.forEach { day ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                        style = SecondaryStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    DayDot(done = day.sessions > 0)
                }
            }
        }
        val success = TutorTheme.colors.success
        if (practisedToday && streak > 0) {
            Text(
                pluralStringResource(R.plurals.summary_today_counts, streak, streak),
                style = SecondaryStyle,
                color = success,
            )
        } else {
            Text(
                stringResource(R.string.summary_today_not_yet),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DayDot(done: Boolean) {
    val green = TutorTheme.colors.success
    val base = Modifier.size(DAY_DOT).clip(CircleShape)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            if (done) {
                base.background(green)
            } else {
                base.border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            },
    ) {
        if (done) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
