package io.github.jithinspace.englishtutor.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.PlanStep
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.SheetShape
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

/** "Lily's plan": this week's focus and the next steps, read only. Closing it changes nothing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanSheet(
    onDismiss: () -> Unit,
    viewModel: PlanViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss, shape = SheetShape) {
        Column(
            modifier =
                Modifier
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.page)
                    .padding(bottom = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(
                stringResource(R.string.plan_title, tutorName()),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            PlanBody(state, onRetry = viewModel::load)
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.plan_close), fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun PlanBody(
    state: PlanUiState,
    onRetry: () -> Unit,
) {
    val plan = state.plan
    when {
        state.loading -> PlanLine(stringResource(R.string.plan_loading))
        state.failed -> {
            PlanLine(stringResource(R.string.plan_failed))
            TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.retry), fontWeight = FontWeight.ExtraBold)
            }
        }
        plan == null || state.isEmpty -> PlanLine(stringResource(R.string.plan_empty, tutorName()))
        else -> {
            plan.changeNote?.let { PlanLine(it) }
            plan.focusSkill?.let { PlanLine(stringResource(R.string.plan_focus, it), strong = true) }
            plan.steps.forEach { PlanStepRow(it) }
        }
    }
}

@Composable
private fun PlanStepRow(step: PlanStep) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(step.title, style = RowTitleStyle, color = MaterialTheme.colorScheme.onSurface)
        if (step.why.isNotBlank()) {
            Text(step.why, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PlanLine(
    text: String,
    strong: Boolean = false,
) {
    Text(
        text = text,
        style = if (strong) RowTitleStyle else SecondaryStyle,
        color = if (strong) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
