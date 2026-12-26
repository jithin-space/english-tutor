package io.github.jithinspace.englishtutor.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.progress.StreakCard
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme
import java.time.LocalDate

/** "Your streak" and a pinned-style main button with a long label, with invented numbers only. */
@Composable
internal fun ProgressPieces(dark: Boolean) {
    val monday = LocalDate.of(2026, 12, 14)
    val days = List(7) { PracticeDay(monday.plusDays(it.toLong()), sessions = if (it == 2) 0 else 1) }
    EnglishTutorTheme(darkTheme = dark) {
        Surface {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(24.dp)) {
                StreakCard(streak = 3, best = 9, practisedDays = 6, days = days)
                PrimaryButton("Practise: Job interview, past tense stories", onClick = {})
            }
        }
    }
}
