package io.github.jithinspace.englishtutor.ui.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import kotlinx.coroutines.delay

/** How long "Thanks, that helps." shows before the screen returns to Settings. */
private const val THANKS_MILLIS = 3_000L

/**
 * "Send feedback" from Settings (#71): words and a kind, no rating, outside any session. Send stays off until there
 * are a few words, with a hint saying so. When it is sent the screen shows a thanks line and goes back by itself.
 */
@Composable
fun FeedbackScreen(
    onBack: () -> Unit,
    viewModel: FeedbackViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.bind(null) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val editable = state.status == FeedbackStatus.Editing || state.status == FeedbackStatus.Saved
    LaunchedEffect(state.status) {
        if (state.status == FeedbackStatus.Sent) {
            delay(THANKS_MILLIS)
            onBack()
        }
    }
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Spacing.backStart)) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_arrow_left), stringResource(R.string.feedback_back))
            }
            Text(
                stringResource(R.string.feedback_screen_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.page),
        ) {
            Spacer(Modifier.height(Spacing.s))
            Text(stringResource(R.string.feedback_stars_title), style = MaterialTheme.typography.titleMedium)
            StarRow(state.rating, enabled = editable, onRate = viewModel::setRating)
            Text(stringResource(R.string.feedback_topics_title), style = MaterialTheme.typography.titleMedium)
            TopicChips(state.topics, enabled = editable, onToggle = viewModel::toggleTopic)
            Text(
                stringResource(R.string.feedback_topics_hint, state.topics.size, MAX_FEEDBACK_TOPICS),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FeedbackTextField(
                text = state.text,
                label = stringResource(R.string.feedback_improve_label),
                enabled = editable,
                onText = viewModel::setText,
                onDictated = viewModel::appendDictation,
            )
            FeedbackStatusLine(state.status, onSendNow = viewModel::sendNow)
            Text(
                stringResource(R.string.feedback_who_reads),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
            modifier =
                Modifier
                    .padding(horizontal = Spacing.page, vertical = Spacing.m)
                    .navigationBarsPadding()
                    .imePadding(),
        ) {
            if (state.status == FeedbackStatus.Editing || state.status == FeedbackStatus.Sending) {
                val sending = state.status == FeedbackStatus.Sending
                PrimaryButton(
                    text = stringResource(if (sending) R.string.feedback_sending else R.string.feedback_send_short),
                    onClick = viewModel::send,
                    enabled = viewModel.canSend() && !sending,
                )
            }
        }
    }
}
