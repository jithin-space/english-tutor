package io.github.jithinspace.englishtutor.ui.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * "How did it feel?" under the corrections on the Summary (#71). It is optional and never blocks leaving: a rating
 * tapped but not sent goes out when the learner leaves. After a rating the form opens for words, a kind and Send.
 */
@Composable
internal fun FeedbackBlock(
    sessionId: String,
    viewModel: FeedbackViewModel,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(sessionId) { viewModel.bind(sessionId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val editable = state.status == FeedbackStatus.Editing || state.status == FeedbackStatus.Saved
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            stringResource(R.string.feedback_title).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        RatingRow(state.rating, enabled = editable, onRate = viewModel::setRating)
        if (state.rating != null) {
            FeedbackTextField(
                text = state.text,
                label = stringResource(R.string.feedback_improve_label),
                enabled = editable,
                onText = viewModel::setText,
                onDictated = viewModel::appendDictation,
            )
            KindChips(state.kind, enabled = editable, onKind = viewModel::setKind)
            if (state.status == FeedbackStatus.Editing || state.status == FeedbackStatus.Sending) {
                OutlinedButton(
                    onClick = viewModel::send,
                    enabled = state.status == FeedbackStatus.Editing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    val sending = state.status == FeedbackStatus.Sending
                    Text(stringResource(if (sending) R.string.feedback_sending else R.string.feedback_send))
                }
            }
            FeedbackStatusLine(state.status, onSendNow = viewModel::sendNow)
            Text(
                stringResource(R.string.feedback_caption),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = Spacing.s),
            )
        }
    }
}
