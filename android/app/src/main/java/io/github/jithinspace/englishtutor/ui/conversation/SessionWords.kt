package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.home.TodayWordsViewModel
import io.github.jithinspace.englishtutor.ui.home.WordPill
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * Today's three words under the topic during a talk; a word gets its tick when an answer says the learner used it.
 * Nothing shows without words (no words today, an old server, no network).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SessionWords(
    said: Set<String>,
    model: TodayWordsViewModel = hiltViewModel(),
) {
    val words by model.words.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.refresh() }
    val today = words ?: return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            stringResource(R.string.words_eyebrow).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            today.words.forEach { word ->
                WordPill(word, said = word.said || word.word.lowercase() in said, onClick = {})
            }
        }
    }
}
