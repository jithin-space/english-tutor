package io.github.jithinspace.englishtutor.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.ui.components.AppSheet
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.LilyMark
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.past.PastClock
import io.github.jithinspace.englishtutor.ui.past.dayLabel
import io.github.jithinspace.englishtutor.ui.past.shareOf
import io.github.jithinspace.englishtutor.ui.past.wholeMinutes
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import java.time.Instant
import java.time.ZoneId

private val BarWidth = 96.dp
private val BarHeight = 8.dp
private const val MARK_DP = 24

/** "Yesterday · stopped halfway": the day, as on the list. */
@Composable
private fun whenText(conversation: Conversation): String {
    val locale = LocalConfiguration.current.locales[0]
    val clock = remember(locale) { PastClock(Instant.now(), ZoneId.systemDefault(), locale) }
    val day =
        dayLabel(
            conversation.startedAt,
            clock,
            stringResource(R.string.past_today),
            stringResource(R.string.past_yesterday),
        )
    val stopped = if (conversation.stoppedHalfway) stringResource(R.string.past_stopped) else null
    return listOfNotNull(day, stopped).joinToString(" · ")
}

/** One small card (drawing 1): "Continue", the topic, when, and Details. The Start button below says the same topic. */
@Composable
internal fun ContinueCard(
    conversation: Conversation,
    onDetails: () -> Unit,
) {
    OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_continue_eyebrow).uppercase(),
                    style = EyebrowStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                EdgeTextButton(onClick = onDetails, atRight = true) {
                    Text(stringResource(R.string.home_continue_details), fontWeight = FontWeight.ExtraBold)
                }
            }
            Text(shownTitle(conversation), style = RowTitleStyle)
            Text(whenText(conversation), style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "Past conversations ›", a quiet link under the card. */
@Composable
internal fun PastLink(onClick: () -> Unit) {
    EdgeTextButton(onClick = onClick) {
        Text(stringResource(R.string.home_past_link), fontWeight = FontWeight.ExtraBold)
    }
}

/** The Details window (drawing 2) when [show] is set; nothing otherwise. */
@Composable
internal fun ContinueDetailsIfShown(
    show: Boolean,
    conversation: Conversation?,
    onContinue: (Conversation) -> Unit,
    onSeeAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!show || conversation == null) return
    ContinueDetails(
        conversation = conversation,
        onContinue = {
            onDismiss()
            onContinue(conversation)
        },
        onSeeAll = {
            onDismiss()
            onSeeAll()
        },
        onDismiss = onDismiss,
    )
}

/** The Details window (drawing 2): what Lily said last, the day and length, the talking share, and Continue. */
@Composable
internal fun ContinueDetails(
    conversation: Conversation,
    onContinue: () -> Unit,
    onSeeAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val minutes = wholeMinutes(conversation.minutes)
    AppSheet(onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.navigationBarsPadding().padding(horizontal = Spacing.page).padding(bottom = Spacing.m),
        ) {
            Text(
                shownTitle(conversation),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "${whenText(conversation)} · " + pluralStringResource(R.plurals.past_minutes_long, minutes, minutes),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            conversation.lastTutorLine?.let { LastLine(it) }
            ShareLine(conversation)
            PrimaryButton(stringResource(R.string.past_continue_topic), onContinue)
            EdgeTextButton(onClick = onSeeAll, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.home_see_all_past), fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun LastLine(text: String) {
    OutlinedCard(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.padding(Spacing.m)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                LilyMark(MARK_DP.dp, open = false)
                Text(
                    stringResource(R.string.home_said_last, tutorName()),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("“$text”", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun ShareLine(conversation: Conversation) {
    val share = shareOf(conversation) ?: return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Row(
            modifier =
                Modifier
                    .width(BarWidth)
                    .height(BarHeight)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        ) {
            if (share > 0f) {
                Row(Modifier.weight(share).height(BarHeight).background(MaterialTheme.colorScheme.onSurface)) {}
            }
            if (share < 1f) Row(Modifier.weight(1f - share).height(BarHeight)) {}
        }
        Text(
            stringResource(R.string.past_you_share, (share * 100).toInt()),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A talk cut off before it had a title still gets a line on the card. */
@Composable
internal fun shownTitle(conversation: Conversation): String =
    conversation.title.ifBlank { stringResource(R.string.home_continue_untitled) }
