package io.github.jithinspace.englishtutor.ui.topic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Situation
import io.github.jithinspace.englishtutor.data.topic.MAX_TOPIC_CHARS
import io.github.jithinspace.englishtutor.data.topic.cleanTopic
import io.github.jithinspace.englishtutor.ui.components.ChoiceTile
import io.github.jithinspace.englishtutor.ui.components.Chooser
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.feedback.DictationButton
import io.github.jithinspace.englishtutor.ui.home.ideaIcon
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import io.github.jithinspace.englishtutor.ui.welcome.TileGrid

/** What Done will do: the learner's own topic, the tutor's pick, or a situation card. */
internal sealed interface TopicChoice {
    data class Own(
        val topic: String,
    ) : TopicChoice

    data object TutorPick : TopicChoice

    /** Done with nothing picked: the window closes and nothing changes (Home keeps its own suggestion). */
    data object Nothing : TopicChoice

    data class Card(
        val situation: Situation,
    ) : TopicChoice
}

/** What is chosen when the window opens: the learner's own topic, a situation card, or neither (the tutor picks). */
internal data class CurrentChoice(
    val topic: String? = null,
    val situationId: String? = null,
    /** "{Tutor} picks the topic" (a surprise) is what today's session is. */
    val surprise: Boolean = false,
    /** Home shows the tutor's own suggestion: no tile is ticked until the learner picks one. */
    val undecided: Boolean = false,
)

private const val ANYTHING = "anything"
private const val TUTOR = "tutor"
private const val NONE = "none"
private const val FIELD_LINES = 2

/**
 * The Change window (join-flow style, one `ChoiceTile` look): "Talk about anything" (its field opens inside the same
 * tile, with recent topics), "{Tutor} picks the topic", then "Or practise a situation" as two columns of cards.
 * Nothing starts here: Done only reports the choice. Without cards the section is left out.
 */
@Composable
internal fun ChooseWhat(
    title: String,
    recent: List<String>,
    situations: List<Situation>,
    current: CurrentChoice,
    onForget: (String) -> Unit,
    onDone: (TopicChoice) -> Unit,
) {
    // The picked tile: ANYTHING, TUTOR or a card id; it starts on what is chosen now, so Done at once changes nothing.
    var picked by rememberSaveable { mutableStateOf(firstPick(current, situations)) }
    var text by rememberSaveable { mutableStateOf(current.topic.orEmpty()) }
    val topic = cleanTopic(text)
    val card = situations.firstOrNull { it.id == picked }
    val ready = picked != ANYTHING || topic.isNotEmpty()
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.padding(bottom = Spacing.m).semantics { heading() },
    )
    Column(verticalArrangement = Arrangement.spacedBy(Chooser.TileGap)) {
        ChoiceTile(
            selected = picked == ANYTHING,
            onClick = { picked = ANYTHING },
            label = stringResource(R.string.topic_anything),
            text = if (situations.isEmpty()) stringResource(R.string.topic_anything_detail) else null,
            icon = R.drawable.ic_pencil_simple,
            modifier = Modifier.fillMaxWidth(),
            extra =
                if (picked == ANYTHING) {
                    { OwnTopicField(text, { text = it.take(MAX_TOPIC_CHARS) }, recent, onForget) }
                } else {
                    null
                },
        )
        ChoiceTile(
            selected = picked == TUTOR,
            onClick = { picked = TUTOR },
            label = stringResource(R.string.topic_pick_title, tutorName()),
            text = if (situations.isEmpty()) stringResource(R.string.topic_pick_detail) else null,
            icon = R.drawable.ic_shuffle,
            modifier = Modifier.fillMaxWidth(),
        )
        if (situations.isNotEmpty()) {
            Column(modifier = Modifier.padding(top = Spacing.s)) {
                Text(
                    stringResource(R.string.topic_situations),
                    style = RowTitleStyle,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.topic_situations_help, tutorName()),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TileGrid(situations) { situation, cell ->
                ChoiceTile(
                    selected = picked == situation.id,
                    onClick = { picked = situation.id },
                    label = situation.title,
                    icon = ideaIcon(situation.icon),
                    modifier = cell,
                )
            }
        }
    }
    PrimaryButton(
        text = stringResource(if (picked == ANYTHING) R.string.topic_use else R.string.topic_done),
        onClick = {
            onDone(
                when {
                    picked == ANYTHING -> TopicChoice.Own(topic)
                    card != null -> TopicChoice.Card(card)
                    picked == NONE -> TopicChoice.Nothing
                    else -> TopicChoice.TutorPick
                },
            )
        },
        enabled = ready,
        modifier = Modifier.padding(top = Spacing.m),
    )
}

/** The tile that starts ticked: what is chosen now, or none on Home's own suggestion (Done then changes nothing). */
private fun firstPick(
    current: CurrentChoice,
    situations: List<Situation>,
): String =
    when {
        current.situationId != null && situations.any { it.id == current.situationId } -> current.situationId
        current.topic != null -> ANYTHING
        current.undecided && !current.surprise -> NONE
        else -> TUTOR
    }

/** The field inside the "Talk about anything" tile, with the recent topics under it. */
@Composable
private fun OwnTopicField(
    text: String,
    onChange: (String) -> Unit,
    recent: List<String>,
    onForget: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = text,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.topic_your)) },
            placeholder = { Text(stringResource(R.string.topic_placeholder)) },
            minLines = FIELD_LINES,
            trailingIcon = {
                DictationButton(stringResource(R.string.topic_dictate)) { onChange(cleanTopic("$text $it")) }
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        RecentChips(recent, onPick = onChange, onForget = onForget)
    }
}
