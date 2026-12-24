package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Consent and the welcome questions are one flow of [total] steps; [filled] of them are done or current. */
const val ONBOARDING_STEPS = 6

/** A thin line of [total] segments, the first [filled] in ink. Decoration: TalkBack reads the eyebrow instead. */
@Composable
fun StepProgress(
    filled: Int,
    total: Int = ONBOARDING_STEPS,
    modifier: Modifier = Modifier,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier.fillMaxWidth()) {
        repeat(total) { index ->
            val color =
                if (index < filled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outlineVariant
            Spacer(Modifier.weight(1f).height(3.dp).background(color))
        }
    }
}
