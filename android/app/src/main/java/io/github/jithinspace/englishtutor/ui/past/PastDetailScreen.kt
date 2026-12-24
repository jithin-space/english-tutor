package io.github.jithinspace.englishtutor.ui.past

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.data.ConversationMessage
import io.github.jithinspace.englishtutor.ui.components.AppSheet
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.LilyMark
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.ReplyLeadStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val LILY_MARK_DP = 28
private const val LEARNER_WIDTH_DP = 320

/**
 * One past conversation (#304): the words, Lily on the left and the learner as a soft block on the right, and
 * "Continue this topic" below. The menu has Delete, which asks once with calm words; the delete itself (with Undo)
 * happens back on the list, so [onDelete] only hands over the id.
 */
@Composable
fun PastDetailScreen(
    onBack: () -> Unit,
    onContinue: (Conversation) -> Unit,
    onDelete: (String) -> Unit,
    viewModel: PastDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val detail = state.detail
    var asking by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        DetailTopBar(detail?.conversation?.title, onBack, canDelete = detail != null) { asking = true }
        when {
            detail != null -> {
                DetailWords(detail.conversation, detail.messages, Modifier.weight(1f))
                PrimaryButton(
                    stringResource(R.string.past_continue_topic),
                    onClick = { onContinue(detail.conversation) },
                    modifier =
                        Modifier.navigationBarsPadding().padding(
                            start = Spacing.page,
                            end = Spacing.page,
                            top = Spacing.m,
                            bottom = Spacing.footer,
                        ),
                )
            }
            state.problem != null -> DetailProblemLine(state.problem == DetailProblem.Gone, viewModel::load, onBack)
            else -> Box(Modifier.weight(1f))
        }
    }
    if (asking && detail != null) {
        DeleteSheet(
            onKeep = { asking = false },
            onDelete = {
                asking = false
                onDelete(detail.conversation.id)
            },
        )
    }
}

@Composable
private fun DetailTopBar(
    title: String?,
    onBack: () -> Unit,
    canDelete: Boolean,
    onAskDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Spacing.backStart)) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_arrow_left), stringResource(R.string.past_back))
        }
        Text(
            title.orEmpty(),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (canDelete) {
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_dots_three), stringResource(R.string.past_menu))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.past_delete)) },
                        onClick = {
                            menu = false
                            onAskDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailWords(
    conversation: Conversation,
    messages: List<ConversationMessage>,
    modifier: Modifier,
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
        contentPadding = PaddingValues(horizontal = Spacing.page, vertical = Spacing.s),
        modifier = modifier.fillMaxWidth(),
    ) {
        item(key = "when") { WhenLine(conversation) }
        itemsIndexed(messages) { _, message ->
            if (message.fromLearner) LearnerLine(message.text) else LilyLine(message.text)
        }
    }
}

@Composable
private fun WhenLine(conversation: Conversation) {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val clock = remember(locale) { PastClock(Instant.now(), zone, locale) }
    val minutes =
        pluralStringResource(
            R.plurals.past_minutes_long,
            wholeMinutes(conversation.minutes),
            wholeMinutes(conversation.minutes),
        )
    val day =
        dayLabel(
            conversation.startedAt,
            clock,
            stringResource(R.string.past_today),
            stringResource(R.string.past_yesterday),
        )
    val time =
        conversation.startedAt?.let {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(it.atZone(zone))
        }
    val line = if (day != null && time != null) stringResource(R.string.past_when, day, time, minutes) else minutes
    Text(line, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LilyLine(text: String) {
    val said = stringResource(R.string.transcript_tutor_said, tutorName(), text)
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said },
    ) {
        LilyMark(LILY_MARK_DP.dp, open = false, modifier = Modifier.padding(top = 2.dp))
        Text(text, style = ReplyLeadStyle, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun LearnerLine(text: String) {
    val said = stringResource(R.string.transcript_you_said, text)
    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
        Text(
            text,
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier =
                Modifier
                    .widthIn(max = LEARNER_WIDTH_DP.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = Spacing.m, vertical = Spacing.s)
                    .clearAndSetSemantics { contentDescription = said },
        )
    }
}

@Composable
private fun DetailProblemLine(
    gone: Boolean,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = Spacing.page, vertical = Spacing.l)) {
        Text(
            stringResource(if (gone) R.string.past_gone else R.string.past_detail_failed),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EdgeTextButton(onClick = if (gone) onBack else onRetry) {
            Text(stringResource(if (gone) R.string.past_back else R.string.past_retry))
        }
    }
}

/** "Delete this conversation?": asks once, in calm words, and says what stays. */
@Composable
private fun DeleteSheet(
    onKeep: () -> Unit,
    onDelete: () -> Unit,
) {
    AppSheet(onDismiss = onKeep) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.navigationBarsPadding().padding(horizontal = Spacing.page).padding(bottom = Spacing.m),
        ) {
            Text(
                stringResource(R.string.past_delete_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.past_delete_body),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onDelete, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(
                    stringResource(R.string.past_delete),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            TextButton(onClick = onKeep, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.past_keep), fontWeight = FontWeight.Bold)
            }
        }
    }
}
