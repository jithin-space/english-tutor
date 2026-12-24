package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Progress
import io.github.jithinspace.englishtutor.data.StartingPoint
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** The first real numbers, shown while the learner is new; later they are measured against it. */
@Composable
internal fun StartingPointCard(start: StartingPoint) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(Spacing.m).semantics(mergeDescendants = true) {},
        ) {
            Text(
                stringResource(R.string.progress_start),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(R.string.progress_start_words, start.words), style = RowTitleStyle)
            Text(
                stringResource(R.string.progress_start_hint),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "What unlocks next": what the learner still needs to talk before a part of Progress appears. */
@Composable
internal fun UnlocksSection(progress: Progress) {
    val locked = progress.unlocks.filter { !it.unlocked && !it.need.isNullOrBlank() }
    if (locked.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Eyebrow(stringResource(R.string.progress_unlocks))
        locked.forEach { unlock ->
            val what =
                when (unlock.id) {
                    "trends" -> R.string.unlock_trends
                    "fillers" -> R.string.unlock_fillers
                    "mistakes" -> R.string.unlock_mistakes
                    else -> null
                }
            what?.let {
                Text(
                    stringResource(it, unlock.need.orEmpty()),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
