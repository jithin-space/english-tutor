package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private const val LARGE_TEXT = 1.3f

/** What the topic row can ask for (#101). */
internal class TopicActions(
    val onAnother: () -> Unit,
    val onRetry: (String) -> Unit,
)

/**
 * "TOPIC  my trip to Kochi  [Another topic]" above the tutor's question, then the "Changing topic…" line or the
 * failure line with "Try again". At large text the button moves under the topic so nothing is cut off.
 */
@Composable
internal fun TopicBar(
    state: ConversationUiState,
    actions: TopicActions,
) {
    // Only a topic the learner chose is shown; "Lily's choice" says nothing.
    val topic = state.topic
    val largeText = LocalConfiguration.current.fontScale > LARGE_TEXT
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) {},
        ) {
            Text(
                topicTitle(topic),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!largeText) AnotherTopic(state.canChangeTopic, actions.onAnother)
        }
        if (largeText) AnotherTopic(state.canChangeTopic, actions.onAnother)
        TopicStatus(state, actions)
    }
}

/** The topic as the row shows it: the learner's own words with a capital letter; empty when the tutor picks. */
internal fun topicTitle(topic: String?): String = topic.orEmpty().replaceFirstChar { it.uppercase() }

@Composable
private fun AnotherTopic(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    EdgeTextButton(onClick = onClick, enabled = enabled, atRight = true) {
        Icon(painterResource(R.drawable.ic_swap), contentDescription = null, modifier = Modifier.size(20.dp))
        Text(stringResource(R.string.practice_another_topic), modifier = Modifier.padding(start = Spacing.s))
    }
}

@Composable
private fun TopicStatus(
    state: ConversationUiState,
    actions: TopicActions,
) {
    val failed = state.topicFailed
    when {
        state.changingTopic ->
            Text(
                stringResource(R.string.practice_changing_topic),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        failed != null ->
            Column(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(stringResource(R.string.practice_topic_failed), style = SecondaryStyle)
                TextButton(onClick = { actions.onRetry(failed) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.retry))
                }
            }
    }
}
