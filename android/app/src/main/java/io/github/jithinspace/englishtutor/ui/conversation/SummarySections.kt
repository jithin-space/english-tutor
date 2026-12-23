package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.ErrorNote
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private const val MAX_CHIPS = 4
private const val MAX_ERRORS = 3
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

@Composable
internal fun FixSection(errors: List<ErrorNote>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        SectionEyebrow(stringResource(R.string.summary_worth_fixing))
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(top = Spacing.s),
        )
        if (errors.isEmpty()) {
            Text(
                stringResource(R.string.summary_no_errors),
                style = RowTitleStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(vertical = Spacing.m),
            )
        }
        errors.shown(MAX_ERRORS, expanded).forEach { ErrorItem(it) }
        val hidden = errors.size - MAX_ERRORS
        if (!expanded && hidden > 0) {
            TextButton(onClick = { expanded = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.summary_show_more_errors, hidden))
            }
        }
    }
}

@Composable
internal fun NextTimeSection(summary: SessionSummary) {
    if (summary.focusNext.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        SectionEyebrow(stringResource(R.string.summary_focus))
        summary.focusNext.take(MAX_FOCUS_CARDS).forEachIndexed { index, tip ->
            val title = summary.focusTitles.getOrNull(index)?.takeIf { it.isNotBlank() } ?: shortTitle(tip)
            FocusCard(title = title, tip = tip)
        }
    }
}

/** The first few words of a focus line, for a title when the server sent none. */
internal fun shortTitle(text: String): String {
    val words = text.trim().split(Regex("\\s+"))
    return words.take(TITLE_WORDS).joinToString(" ")
}

/** Who did the talking: the tutor's name comes from the server. */
@Composable
internal fun tutorWordsLabel(words: Int): String = stringResource(R.string.summary_words_tutor, tutorName(), words)
