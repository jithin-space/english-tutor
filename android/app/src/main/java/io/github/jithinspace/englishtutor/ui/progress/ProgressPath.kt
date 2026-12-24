package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.PlanStep
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.plan.PlanUiState
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** "Your path": the next step with its reason, then the steps after it. The one main button starts it. */
@Composable
internal fun PathSection(
    plan: PlanUiState,
    onPractise: () -> Unit,
) {
    val steps = plan.plan?.steps.orEmpty()
    val next = steps.firstOrNull() ?: return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Eyebrow(stringResource(R.string.progress_path))
        plan.plan?.changeNote?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StepBlock(next, stringResource(R.string.path_next))
        steps.drop(1).forEach { StepBlock(it, stringResource(R.string.path_then)) }
        PrimaryButton(
            stringResource(R.string.path_practise, next.title),
            onClick = onPractise,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StepBlock(
    step: PlanStep,
    marker: String,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).semantics(mergeDescendants = true) {},
    ) {
        Text(marker, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(step.title, style = RowTitleStyle)
        if (step.why.isNotBlank()) {
            Text(step.why, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
