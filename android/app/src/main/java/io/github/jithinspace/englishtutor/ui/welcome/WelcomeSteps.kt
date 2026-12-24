package io.github.jithinspace.englishtutor.ui.welcome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.ONBOARDING_STEPS
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.LearnerWordsStyle
import io.github.jithinspace.englishtutor.ui.theme.PillShape
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

@Composable
internal fun StepContent(
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
    autoAdvance: Boolean,
) {
    // Consent is step 1 of the flow, so the first question is step 2.
    val number = state.step.ordinal + 2
    val eyebrow =
        when (state.step) {
            WelcomeStep.Guide -> stringResource(R.string.welcome_eyebrow_ready)
            else -> stringResource(R.string.welcome_eyebrow_step, number, ONBOARDING_STEPS)
        }
    when (state.step) {
        WelcomeStep.Name -> NameStep(eyebrow, state, viewModel)
        WelcomeStep.Why -> WhyStep(eyebrow, state, viewModel)
        WelcomeStep.Work -> WorkStep(eyebrow, state, viewModel)
        WelcomeStep.Level -> LevelStep(eyebrow, state, viewModel, autoAdvance)
        WelcomeStep.Age -> AgeStep(eyebrow, state, viewModel, autoAdvance)
        WelcomeStep.Guide -> GuideStep(eyebrow)
    }
}

@Composable
private fun NameStep(
    eyebrow: String,
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
) {
    StepHeader(eyebrow, stringResource(R.string.welcome_name_title), stringResource(R.string.welcome_name_help))
    val problem = state.nameProblem
    OutlinedTextField(
        value = state.name,
        onValueChange = viewModel::onNameChange,
        label = { Text(stringResource(R.string.welcome_name_label)) },
        supportingText = {
            Text(
                stringResource(
                    when (problem) {
                        NameProblem.NotLetters -> R.string.welcome_name_letters_only
                        NameProblem.TooLong -> R.string.welcome_name_too_long
                        null -> R.string.welcome_name_rule
                    },
                ),
            )
        },
        isError = problem != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhyStep(
    eyebrow: String,
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
) {
    StepHeader(eyebrow, stringResource(R.string.welcome_why_title), stringResource(R.string.welcome_why_help))
    val atLimit = state.goals.size >= MAX_GOALS_SHOWN
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Goal.entries.forEach { goal ->
            val selected = goal in state.goals
            ChoiceChip(
                selected = selected,
                enabled = selected || !atLimit,
                label = stringResource(goal.label),
                onClick = { viewModel.toggleGoal(goal) },
            )
        }
    }
    Spacer(Modifier.size(Spacing.s))
    Text(
        if (atLimit) {
            stringResource(R.string.welcome_why_limit)
        } else {
            stringResource(R.string.welcome_why_count, state.goals.size, MAX_GOALS_SHOWN)
        },
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (Goal.Other in state.goals) {
        Spacer(Modifier.size(Spacing.m))
        OutlinedTextField(
            value = state.otherGoal,
            onValueChange = viewModel::onOtherGoalChange,
            label = { Text(stringResource(R.string.welcome_other_label)) },
            singleLine = true,
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private const val MAX_GOALS_SHOWN = 3

/** A chip whose selected state is plain to see: filled with the accent, a check mark and a border, not colour alone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceChip(
    selected: Boolean,
    enabled: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, style = LearnerWordsStyle) },
        // The tick's room is always there (clear when not chosen), so a chip keeps its width and nothing moves.
        leadingIcon = {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = if (selected) scheme.background else Color.Transparent,
                modifier = Modifier.size(18.dp),
            )
        },
        colors =
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = scheme.onSurface,
                selectedLabelColor = scheme.background,
                selectedLeadingIconColor = scheme.background,
            ),
        border =
            FilterChipDefaults.filterChipBorder(
                enabled = enabled,
                selected = selected,
                borderColor = scheme.outline,
                selectedBorderColor = scheme.onSurface,
                borderWidth = 1.dp,
                selectedBorderWidth = 2.dp,
            ),
        shape = PillShape,
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkStep(
    eyebrow: String,
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
) {
    StepHeader(eyebrow, stringResource(R.string.welcome_work_title), stringResource(R.string.welcome_work_help))
    OutlinedTextField(
        value = state.work,
        onValueChange = viewModel::onWorkChange,
        label = { Text(stringResource(R.string.welcome_work_label)) },
        singleLine = true,
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.size(Spacing.m))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        WorkField.entries.forEach { field ->
            ChoiceChip(
                selected = state.work.equals(field.value, ignoreCase = true),
                enabled = true,
                label = stringResource(field.label),
                onClick = { viewModel.onWorkChange(field.value) },
            )
        }
    }
}

@Composable
private fun LevelStep(
    eyebrow: String,
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
    autoAdvance: Boolean,
) {
    StepHeader(eyebrow, stringResource(R.string.welcome_level_title), stringResource(R.string.welcome_level_help))
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        LevelChoice.entries.forEach { choice ->
            ChoiceRow(
                selected = state.level == choice.level,
                title = stringResource(choice.title),
                text = stringResource(choice.text),
                onPick = { viewModel.pickLevel(choice.level, autoAdvance) },
            )
        }
    }
    val picked = LevelChoice.entries.find { it.level == state.level }
    Reaction(picked?.let { stringResource(R.string.welcome_level_reaction, stringResource(it.title)) })
}

@Composable
private fun AgeStep(
    eyebrow: String,
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
    autoAdvance: Boolean,
) {
    StepHeader(eyebrow, stringResource(R.string.welcome_age_title), stringResource(R.string.welcome_age_help))
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        AgeChoice.entries.forEach { choice ->
            ChoiceRow(
                selected = state.age == choice.group,
                title = stringResource(choice.label),
                text = null,
                onPick = { viewModel.pickAge(choice.group, autoAdvance) },
            )
        }
    }
    val picked = AgeChoice.entries.find { it.group == state.age }
    Reaction(picked?.let { stringResource(R.string.welcome_age_reaction, stringResource(it.label)) })
}

/** One option of a single-choice step: the whole row is the control, with a radio mark on the right. */
@Composable
private fun ChoiceRow(
    selected: Boolean,
    title: String,
    text: String?,
    onPick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
        border =
            BorderStroke(
                if (selected) 2.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
            ),
        modifier =
            Modifier.fillMaxWidth().selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onPick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s).heightIn(min = 56.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = RowTitleStyle, color = MaterialTheme.colorScheme.onBackground)
                if (text != null) Text(text, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.onSurface),
            )
        }
    }
}

@Composable
private fun GuideStep(eyebrow: String) {
    StepHeader(eyebrow, stringResource(R.string.welcome_guide_title), null)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        listOf(R.string.welcome_guide_1, R.string.welcome_guide_2, R.string.welcome_guide_3).forEachIndexed { i, line ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.Top) {
                Text(
                    "${i + 1}",
                    style = RowTitleStyle,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(24.dp),
                )
                Text(stringResource(line), style = LearnerWordsStyle, color = MaterialTheme.colorScheme.onBackground)
            }
        }
    }
    Spacer(Modifier.size(Spacing.l))
    Text(
        stringResource(R.string.welcome_guide_later),
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
