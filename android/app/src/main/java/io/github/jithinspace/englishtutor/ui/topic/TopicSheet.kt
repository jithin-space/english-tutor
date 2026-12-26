package io.github.jithinspace.englishtutor.ui.topic

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Situation
import io.github.jithinspace.englishtutor.data.topic.MAX_TOPIC_CHARS
import io.github.jithinspace.englishtutor.data.topic.cleanTopic
import io.github.jithinspace.englishtutor.ui.components.AppSheet
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.feedback.DictationButton
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private val BACK_ARROW_INSET = 12.dp

private const val FIELD_LINES = 2

/**
 * "What shall we talk about?" (#101, #201): talk about anything, let the tutor pick, or practise one of the
 * [situations]. [onChosen] gets the learner's own topic, or null when the tutor picks; [onSituation] a chosen card.
 * Closing the sheet chooses nothing and starts nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicSheet(
    title: String,
    onChosen: (String?) -> Unit,
    onDismiss: () -> Unit,
    ownOnly: Boolean = false,
    situations: List<Situation> = emptyList(),
    currentTopic: String? = null,
    currentSituation: String? = null,
    currentSurprise: Boolean = false,
    undecided: Boolean = false,
    onSituation: (Situation) -> Unit = {},
    viewModel: TopicViewModel = hiltViewModel(),
) {
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    AppSheet(onDismiss) {
        Column(
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.page)
                    .padding(bottom = Spacing.m),
        ) {
            if (ownOnly) {
                OwnTopic(
                    recent = recent,
                    title = title,
                    ownOnly = true,
                    onBack = onDismiss,
                    onStart = { topic ->
                        viewModel.remember(topic)
                        onChosen(topic)
                    },
                    onForget = viewModel::forget,
                    onTutorPick = { onChosen(null) },
                )
            } else {
                ChooseWhat(
                    title = title,
                    recent = recent,
                    situations = situations,
                    current = CurrentChoice(currentTopic, currentSituation, currentSurprise, undecided),
                    onForget = viewModel::forget,
                    onDone = { choice ->
                        when (choice) {
                            is TopicChoice.Own -> {
                                viewModel.remember(choice.topic)
                                onChosen(choice.topic)
                            }
                            TopicChoice.TutorPick -> onChosen(null)
                            TopicChoice.Nothing -> onDismiss()
                            is TopicChoice.Card -> onSituation(choice.situation)
                        }
                    },
                )
            }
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
        // The arrow itself sits on the page margin: the 48 dp touch box reaches 12 dp past it.
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp).offset(x = (-BACK_ARROW_INSET))) {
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
