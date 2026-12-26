package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.ErrorNote
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private const val MAX_CHIPS = 4
private const val MAX_PRACTISE_ROWS = 3
private const val MAX_FOCUS_CARDS = 2
private const val TITLE_WORDS = 3

@Composable
internal fun SectionEyebrow(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text.uppercase(),
        style = EyebrowStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
internal fun WentWellSection(strengths: List<String>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        SectionEyebrow(stringResource(R.string.summary_strengths))
        if (strengths.isEmpty()) {
            Text(
                stringResource(R.string.summary_well_empty),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            StrengthChips(
                strengths = strengths.shown(MAX_CHIPS, expanded),
                hidden = if (expanded) 0 else (strengths.size - MAX_CHIPS).coerceAtLeast(0),
                onShowAll = { expanded = true },
            )
        }
    }
}

/** WORTH FIXING: one "A better way" card per mistake, each with a play button for the better sentence. */
@Composable
internal fun FixSection(
    errors: List<ErrorNote>,
    voicePage: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        SectionEyebrow(stringResource(R.string.summary_worth_fixing))
        errors.take(MAX_PRACTISE_ROWS).forEach { CorrectionCard(it, voicePage) }
    }
}

/** TRY NEXT TIME: one line with the bulb, the first tip. Nothing when the server sent none. */
@Composable
internal fun TryNextSection(summary: SessionSummary) {
    val tip = summary.focusNext.firstOrNull { it.isNotBlank() } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        SectionEyebrow(stringResource(R.string.summary_try_next))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.semantics(true) {}) {
            Icon(
                painterResource(R.drawable.ic_lightbulb),
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp).size(20.dp),
            )
            Text(tip, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
        }
    }
}

@Composable
internal fun NextTimeSection(
    summary: SessionSummary,
    max: Int = MAX_FOCUS_CARDS,
    withTip: Boolean = true,
) {
    if (summary.focusNext.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        SectionEyebrow(stringResource(R.string.summary_focus))
        summary.focusNext.take(max).forEachIndexed { index, tip ->
            val title = summary.focusTitles.getOrNull(index)?.takeIf { it.isNotBlank() } ?: shortTitle(tip)
            FocusCard(
                title = title,
                tip = if (withTip) tip else title,
                why = focusWhy(summary, index),
                example = focusExample(summary, index),
            )
        }
    }
}

/** Why the focus area at [index] matters; "" when the server sent none (a blank one is not drawn). */
internal fun focusWhy(
    summary: SessionSummary,
    index: Int,
): String =
    summary.focusWhy
        .getOrNull(index)
        ?.trim()
        .orEmpty()

/** A better way to say it for the focus area at [index]; "" when there is none. */
internal fun focusExample(
    summary: SessionSummary,
    index: Int,
): String =
    summary.focusExample
        .getOrNull(index)
        ?.trim()
        .orEmpty()

/** The title of the first thing to work on (the next-step button starts a talk on it), or null when there is none. */
internal fun firstFocusTitle(summary: SessionSummary): String? =
    summary.focusTitles.firstOrNull()?.takeIf { it.isNotBlank() }
        ?: summary.focusNext
            .firstOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let(::shortTitle)

/** The first few words of a focus line, for a title when the server sent none. */
internal fun shortTitle(text: String): String {
    val words = text.trim().split(Regex("\\s+"))
    return words.take(TITLE_WORDS).joinToString(" ")
}

/** Who did the talking: the tutor's name comes from the server. */
@Composable
internal fun tutorWordsLabel(words: Int): String = stringResource(R.string.summary_words_tutor, tutorName(), words)
