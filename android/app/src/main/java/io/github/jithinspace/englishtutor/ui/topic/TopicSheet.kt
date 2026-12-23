package io.github.jithinspace.englishtutor.ui.topic

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.topic.MAX_TOPIC_CHARS
import io.github.jithinspace.englishtutor.data.topic.cleanTopic
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.feedback.DictationButton
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.SheetShape
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private val RowHeight = 72.dp
private const val FIELD_LINES = 2

/**
 * "What shall we talk about?" (#101): talk about anything, or let the tutor pick. [onChosen] gets the learner's own
 * topic, or null when the tutor picks. Closing the sheet chooses nothing and starts nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicSheet(
    title: String,
    onChosen: (String?) -> Unit,
    onDismiss: () -> Unit,
    ownOnly: Boolean = false,
    viewModel: TopicViewModel = hiltViewModel(),
) {
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    var typing by remember { mutableStateOf(ownOnly) }
    ModalBottomSheet(onDismissRequest = onDismiss, shape = SheetShape) {
        Column(
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.page)
                    .padding(bottom = Spacing.m),
        ) {
            if (typing) {
                OwnTopic(
                    recent = recent,
                    title = title,
                    ownOnly = ownOnly,
                    onBack = { if (ownOnly) onDismiss() else typing = false },
                    onStart = { topic ->
                        viewModel.remember(topic)
                        onChosen(topic)
                    },
                    onForget = viewModel::forget,
                    onTutorPick = { onChosen(null) },
                )
            } else {
                Choice(title = title, onAnything = { typing = true }, onTutorPick = { onChosen(null) })
            }
        }
    }
}

@Composable
private fun Choice(
    title: String,
    onAnything: () -> Unit,
    onTutorPick: () -> Unit,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.padding(bottom = Spacing.m).semantics { heading() },
    )
    ChoiceRow(
        icon = R.drawable.ic_chat_text,
        title = stringResource(R.string.topic_anything),
        detail = stringResource(R.string.topic_anything_detail),
        onClick = onAnything,
    )
    ChoiceRow(
        icon = R.drawable.ic_shuffle,
        title = stringResource(R.string.topic_pick, tutorName()),
        detail = stringResource(R.string.topic_pick_detail),
        onClick = onTutorPick,
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ChoiceRow(
    icon: Int,
    title: String,
    detail: String,
    onClick: () -> Unit,
) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier = Modifier.fillMaxWidth().heightIn(min = RowHeight).clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
        Column(modifier = Modifier.weight(1f).padding(vertical = Spacing.s)) {
            Text(title, style = RowTitleStyle)
            Text(detail, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OwnTopic(
    title: String,
    ownOnly: Boolean,
    recent: List<String>,
    onBack: () -> Unit,
    onStart: (String) -> Unit,
    onForget: (String) -> Unit,
    onTutorPick: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val topic = cleanTopic(text)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_arrow_left), stringResource(R.string.topic_back))
        }
        Text(
            text = if (ownOnly) title else stringResource(R.string.topic_your),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it.take(MAX_TOPIC_CHARS) },
        label = { Text(stringResource(R.string.topic_label)) },
        placeholder = { Text(stringResource(R.string.topic_placeholder)) },
        minLines = FIELD_LINES,
        trailingIcon = {
            DictationButton(stringResource(R.string.topic_dictate)) { text = cleanTopic("$text $it") }
        },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.s),
    )
    RecentChips(recent, onPick = { text = it }, onForget = onForget)
    PrimaryButton(
        text = stringResource(R.string.topic_start),
        onClick = { onStart(topic) },
        enabled = topic.isNotEmpty(),
        modifier = Modifier.padding(top = Spacing.m),
    )
    if (topic.isEmpty()) {
        Text(
            stringResource(R.string.topic_hint),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.s),
        )
    }
    if (!ownOnly) {
        TextButton(onClick = onTutorPick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.topic_skip, tutorName()))
        }
    }
}
