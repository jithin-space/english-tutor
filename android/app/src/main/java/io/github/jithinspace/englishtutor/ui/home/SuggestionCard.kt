package io.github.jithinspace.englishtutor.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Suggestion
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

/**
 * Lily's suggestion as one button: "Continue ..." when the learner stopped halfway, else "Start ...". Nothing starts
 * until the learner taps it. "Not now" brings today's Start button back.
 */
@Composable
internal fun SuggestionCard(
    suggestion: Suggestion,
    note: String?,
    onAccept: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        note?.let {
            Text(it, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = stringResource(R.string.home_suggestion_lead, tutorName()),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = suggestion.title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (suggestion.why.isNotBlank()) {
            Text(suggestion.why, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        suggestion.recap?.let {
            Text(
                text = stringResource(R.string.home_suggestion_recap, tutorName(), it),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        PrimaryButton(text = suggestionLabel(suggestion), onClick = onAccept)
        TextButton(onClick = onNotNow, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(
                stringResource(R.string.home_suggestion_not_now),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun suggestionLabel(suggestion: Suggestion): String =
    if (suggestion.isResume) {
        stringResource(R.string.home_suggestion_continue, suggestion.title)
    } else {
        stringResource(R.string.home_suggestion_start, suggestion.title)
    }
