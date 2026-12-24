package io.github.jithinspace.englishtutor.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.TodayWord
import io.github.jithinspace.englishtutor.data.TodayWords
import io.github.jithinspace.englishtutor.ui.components.AppSheet
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** "Say each word once": today's three words as pills (a tick once said); a tap shows the meaning and an example. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordsCard(words: TodayWords) {
    var open by remember { mutableStateOf<TodayWord?>(null) }
    OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(
                stringResource(R.string.words_eyebrow).uppercase(),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.words_title), style = RowTitleStyle)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                words.words.forEach { word -> WordPill(word) { open = word } }
            }
            if (words.weekTotal > 0) {
                Text(
                    stringResource(R.string.words_week, words.weekSaid, words.weekTotal),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    open?.let { WordSheet(it) { open = null } }
}

@Composable
internal fun WordPill(
    word: TodayWord,
    said: Boolean = word.said,
    onClick: () -> Unit,
) {
    val saidText = stringResource(R.string.words_said_description, word.word)
    AssistChip(
        onClick = onClick,
        label = { Text(if (said) "\u2713 ${word.word}" else word.word) },
        modifier = if (said) Modifier.semantics { contentDescription = saidText } else Modifier,
    )
}

@Composable
private fun WordSheet(
    word: TodayWord,
    onDismiss: () -> Unit,
) {
    AppSheet(onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
            modifier = Modifier.navigationBarsPadding().padding(horizontal = Spacing.page).padding(bottom = Spacing.m),
        ) {
            Text(word.word, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            if (word.meaning.isNotBlank()) Text(word.meaning, style = MaterialTheme.typography.bodyLarge)
            if (word.example.isNotBlank()) {
                Text(
                    stringResource(R.string.words_example, word.example),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
