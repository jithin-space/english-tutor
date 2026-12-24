package io.github.jithinspace.englishtutor.ui.feedback

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.feedback.FeedbackKind
import io.github.jithinspace.englishtutor.data.feedback.FeedbackTopic
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private val Target = 48.dp
private val ChipShape = RoundedCornerShape(percent = 50)
private const val TEXT_LINES = 3

@Composable
private fun muted() = MaterialTheme.colorScheme.onSurfaceVariant

/** The free text, with a microphone for dictation. The learner can edit what was dictated before sending. */
@Composable
internal fun FeedbackTextField(
    text: String,
    label: String,
    enabled: Boolean,
    onText: (String) -> Unit,
    onDictated: (String) -> Unit,
) {
    OutlinedTextField(
        value = text,
        onValueChange = onText,
        enabled = enabled,
        label = { Text(label) },
        minLines = TEXT_LINES,
        trailingIcon = {
            if (enabled) DictationButton(stringResource(R.string.feedback_dictate), onDictated)
        },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Opens the phone's own speech input; hidden when the phone has none. */
@Composable
internal fun DictationButton(
    description: String,
    onDictated: (String) -> Unit,
) {
    val context = LocalContext.current
    val intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                    ?.let(onDictated)
            }
        }
    if (intent.resolveActivity(context.packageManager) == null) return
    IconButton(onClick = { launcher.launch(intent) }, modifier = Modifier.size(Target)) {
        Icon(
            painter = painterResource(R.drawable.ic_microphone),
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Bug, Idea, Tutor reply, Other: one is chosen, with a check as well as the border. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KindChips(
    kind: FeedbackKind,
    enabled: Boolean,
    onKind: (FeedbackKind) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        FeedbackKind.entries.forEach { option ->
            val selected = option == kind
            val border =
                if (selected) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                modifier =
                    Modifier
                        .heightIn(min = Target)
                        .background(MaterialTheme.colorScheme.surface, ChipShape)
                        .border(border, ChipShape)
                        .clickable(enabled = enabled, role = Role.RadioButton) { onKind(option) }
                        .semantics { this.selected = selected }
                        .padding(horizontal = Spacing.l, vertical = Spacing.s),
            ) {
                if (selected) {
                    Icon(painterResource(R.drawable.ic_check), null, modifier = Modifier.size(16.dp))
                }
                Text(stringResource(kindLabel(option)), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private fun kindLabel(kind: FeedbackKind): Int =
    when (kind) {
        FeedbackKind.Bug -> R.string.feedback_kind_bug
        FeedbackKind.Idea -> R.string.feedback_kind_idea
        FeedbackKind.Tutor -> R.string.feedback_kind_tutor
        FeedbackKind.Other -> R.string.feedback_kind_other
    }

/** The calm line after sending: sent, or kept on the phone (never an error colour). */
@Composable
internal fun FeedbackStatusLine(
    status: FeedbackStatus,
    onSendNow: () -> Unit,
) {
    when (status) {
        FeedbackStatus.Sent ->
            StatusRow(R.drawable.ic_check, stringResource(R.string.feedback_sent), null, onSendNow)
        FeedbackStatus.Saved ->
            StatusRow(
                R.drawable.ic_check,
                stringResource(R.string.feedback_saved),
                stringResource(R.string.feedback_send_now),
                onSendNow,
            )
        else -> Unit
    }
}

@Composable
private fun StatusRow(
    icon: Int,
    text: String,
    action: String?,
    onAction: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Icon(painterResource(icon), null, modifier = Modifier.size(20.dp), tint = muted())
            Text(text, style = SecondaryStyle, color = muted(), modifier = Modifier.padding(vertical = Spacing.s))
        }
        if (action != null) {
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = Target)) {
                Text(action)
            }
        }
    }
}

/** Voice, Conversation, Design, Speed, Problem, Idea: up to three, each with a check as well as the border. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TopicChips(
    topics: Set<FeedbackTopic>,
    enabled: Boolean,
    onToggle: (FeedbackTopic) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        FeedbackTopic.entries.forEach { option ->
            val selected = option in topics
            val border =
                if (selected) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                modifier =
                    Modifier
                        .heightIn(min = Target)
                        .background(MaterialTheme.colorScheme.surface, ChipShape)
                        .border(border, ChipShape)
                        .clickable(enabled = enabled, role = Role.Checkbox) { onToggle(option) }
                        .semantics { this.selected = selected }
                        .padding(horizontal = Spacing.l, vertical = Spacing.s),
            ) {
                if (selected) {
                    Icon(painterResource(R.drawable.ic_check), null, modifier = Modifier.size(16.dp))
                }
                Text(stringResource(topicLabel(option)), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private fun topicLabel(topic: FeedbackTopic): Int =
    when (topic) {
        FeedbackTopic.Voice -> R.string.feedback_topic_voice
        FeedbackTopic.Conversation -> R.string.feedback_topic_conversation
        FeedbackTopic.Design -> R.string.feedback_topic_design
        FeedbackTopic.Speed -> R.string.feedback_topic_speed
        FeedbackTopic.Problem -> R.string.feedback_topic_problem
        FeedbackTopic.Idea -> R.string.feedback_topic_idea
    }
