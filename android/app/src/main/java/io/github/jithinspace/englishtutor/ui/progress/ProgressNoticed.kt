package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Mistake
import io.github.jithinspace.englishtutor.data.MistakeState
import io.github.jithinspace.englishtutor.data.Progress
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.tutorName

/** "What Lily noticed": mistakes that keep coming, in words. Only after enough talks, so it is empty before. */
@Composable
internal fun NoticedSection(progress: Progress) {
    val unlock = progress.unlocks.firstOrNull { it.id == "mistakes" }
    if (progress.mistakes.isEmpty() && unlock?.unlocked != false) return
    Column {
        Eyebrow(stringResource(R.string.progress_noticed, tutorName()))
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(top = Spacing.s),
        )
        progress.mistakes.forEach { MistakeRow(it) }
    }
}

@Composable
private fun MistakeRow(mistake: Mistake) {
    val (state, color) =
        when (mistake.state) {
            MistakeState.Working -> R.string.mistake_working to MaterialTheme.colorScheme.onSurfaceVariant
            MistakeState.CameBack -> R.string.mistake_came_back to MaterialTheme.colorScheme.onSurfaceVariant
            MistakeState.Fixed -> R.string.mistake_fixed to TutorTheme.colors.success
        }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.m).semantics(mergeDescendants = true) {},
    ) {
        Text(mistake.label, style = RowTitleStyle)
        Text(stringResource(state), style = SecondaryStyle, color = color)
        if (mistake.example.isNotBlank() && mistake.fix.isNotBlank()) {
            Text(
                stringResource(R.string.mistake_example, mistake.example, mistake.fix),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            pluralStringResource(R.plurals.mistake_talks, mistake.talks, mistake.talks),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
