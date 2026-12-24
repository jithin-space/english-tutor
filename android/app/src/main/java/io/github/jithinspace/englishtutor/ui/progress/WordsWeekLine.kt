package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.home.TodayWordsViewModel
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle

/** "Words this week: 9 of 12" under the week's bars; nothing without words (none yet, an old server). */
@Composable
internal fun WordsWeekLine(model: TodayWordsViewModel = hiltViewModel()) {
    val words by model.words.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.refresh() }
    val week = words?.takeIf { it.weekTotal > 0 } ?: return
    Text(
        stringResource(R.string.words_progress_week, week.weekSaid, week.weekTotal),
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
