package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.TodayWords
import io.github.jithinspace.englishtutor.ui.home.WordPill
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** "Today's words 2 of 3": the words with a tick for each one said, as the server counts them after this talk. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SummaryWords(
    words: TodayWords,
    saidInTalk: List<String>,
) {
    val just = saidInTalk.map { it.lowercase() }.toSet()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            stringResource(R.string.words_summary_eyebrow).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            words.words.forEach { word ->
                WordPill(word, said = word.said || word.word.lowercase() in just, onClick = {})
            }
        }
        Text(
            stringResource(R.string.words_summary_count, words.said, words.total),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
