package io.github.jithinspace.englishtutor.ui.topic

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Situation
import io.github.jithinspace.englishtutor.ui.home.ideaIcon
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import kotlinx.coroutines.delay

/** What a tap on a row of the list reports: the learner's own topic, a surprise topic, or a situation card. */
internal sealed interface TopicChoice {
    data class Own(
        val topic: String,
    ) : TopicChoice

    /** "Surprise me": the server picks a topic from its own list when the talk starts. */
    data object TutorPick : TopicChoice

    data class Card(
        val situation: Situation,
    ) : TopicChoice
}

/** What is chosen when the list opens: the learner's own topic, a situation card, a surprise, or nothing yet. */
internal data class CurrentChoice(
    val topic: String? = null,
    val situationId: String? = null,
    /** "Surprise me" is what today's session is. */
    val surprise: Boolean = false,
    /** Home shows the tutor's own suggestion: no row is ticked until the learner picks one. */
    val undecided: Boolean = false,
)

private const val ANYTHING = "anything"
private const val SURPRISE = "surprise"
private const val NONE = "none"
private const val CLOSE_DELAY_MILLIS = 150L
private const val ROW_DP = 56
private const val ROW_WITH_LINE_DP = 64
private const val SLOT_DP = 28
private const val ICON_DP = 24
private const val TICK_DP = 22

/**
 * "What shall we talk about?" as one list of rows (Arjun's topic-sheet-spec-v1): "Talk about anything" (opens its
 * own field), "Surprise me", then the situations, each with its own icon. A tap on a row ticks it and closes the
 * sheet after a moment; nothing starts here, Home shows the choice and Start talking starts it. No Done button.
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
    var typing by rememberSaveable { mutableStateOf(false) }
    if (typing) {
        OwnTopic(
            title = title,
            ownOnly = false,
            initial = current.topic.orEmpty(),
            recent = recent,
            onBack = { typing = false },
            onStart = { onDone(TopicChoice.Own(it)) },
            onForget = onForget,
        )
        return
    }
    // The row just tapped: ticked at once, the sheet closes a moment later.
    var tapped by rememberSaveable { mutableStateOf<String?>(null) }
    val ticked = tapped ?: tickedRow(current, situations)
    LaunchedEffect(tapped) {
        val key = tapped ?: return@LaunchedEffect
        delay(CLOSE_DELAY_MILLIS)
        val card = situations.firstOrNull { it.id == key }
        onDone(if (card != null) TopicChoice.Card(card) else TopicChoice.TutorPick)
    }
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.padding(bottom = Spacing.s).semantics { heading() },
    )
    TopicRow(
        icon = R.drawable.ic_pencil_simple,
        title = stringResource(R.string.topic_anything),
        detail = current.topic,
        chosen = ticked == ANYTHING,
        onClick = { typing = true },
    )
    TopicRow(
        icon = R.drawable.ic_shuffle,
        title = stringResource(R.string.topic_surprise),
        detail = stringResource(R.string.topic_surprise_detail, tutorName()),
        chosen = ticked == SURPRISE,
        onClick = { if (tapped == null) tapped = SURPRISE },
    )
    if (situations.isNotEmpty()) {
        Text(
            stringResource(R.string.topic_situations_label, tutorName()).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.l, bottom = Spacing.s).semantics { heading() },
        )
        situations.forEach { situation ->
            TopicRow(
                icon = ideaIcon(situation.icon),
                title = situation.title,
                detail = null,
                chosen = ticked == situation.id,
                onClick = { if (tapped == null) tapped = situation.id },
            )
        }
    }
}

/** The row that is ticked when the list opens: what is chosen now, or none on Home's own suggestion. */
private fun tickedRow(
    current: CurrentChoice,
    situations: List<Situation>,
): String =
    when {
        current.situationId != null && situations.any { it.id == current.situationId } -> current.situationId
        current.topic != null -> ANYTHING
        current.undecided && !current.surprise -> NONE
        else -> SURPRISE
    }

/** One row: icon, title (bold when chosen), an optional second line, and the one tick on the right. */
@Composable
private fun TopicRow(
    @DrawableRes icon: Int,
    title: String,
    detail: String?,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = (if (detail.isNullOrBlank()) ROW_DP else ROW_WITH_LINE_DP).dp)
                    .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick),
        ) {
            Box(Modifier.size(SLOT_DP.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(ICON_DP.dp),
                )
            }
            Spacer(Modifier.width(Spacing.m))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!detail.isNullOrBlank()) {
                    Text(
                        detail,
                        style = SecondaryStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Box(Modifier.size(SLOT_DP.dp), contentAlignment = Alignment.Center) {
                if (chosen) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(TICK_DP.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
