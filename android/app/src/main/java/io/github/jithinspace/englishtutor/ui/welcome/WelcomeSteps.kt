package io.github.jithinspace.englishtutor.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.ChoiceListRow
import io.github.jithinspace.englishtutor.ui.components.ChoiceTile
import io.github.jithinspace.englishtutor.ui.components.Chooser
import io.github.jithinspace.englishtutor.ui.components.ChooserHelper
import io.github.jithinspace.englishtutor.ui.components.LevelBars
import io.github.jithinspace.englishtutor.ui.components.ONBOARDING_STEPS
import io.github.jithinspace.englishtutor.ui.components.neutralFieldColors
import io.github.jithinspace.englishtutor.ui.profile.NameSoundField
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

@Composable
internal fun StepContent(
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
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
        WelcomeStep.Tutor -> TutorStep(state, viewModel)
        WelcomeStep.Why -> WhyStep(eyebrow, state, viewModel)
        WelcomeStep.Work -> WorkStep(eyebrow, state, viewModel)
        WelcomeStep.Level -> LevelStep(eyebrow, state, viewModel)
        WelcomeStep.Age -> AgeStep(eyebrow, state, viewModel)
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
        colors = neutralFieldColors(),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(Spacing.m))
    val hearing by viewModel.hearing.state.collectAsStateWithLifecycle()
    NameSoundField(
        name = state.name,
        sound = state.nameSound,
        hearing = hearing,
        onSoundChange = viewModel::onNameSoundChange,
        onHear = viewModel.hearing::hear,
    )
}

@Composable
private fun WhyStep(
    eyebrow: String,
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
) {
    StepHeader(eyebrow, stringResource(R.string.welcome_why_title), null)
    val atLimit = state.goals.size >= MAX_GOALS_SHOWN
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        ChooserHelper(
            text =
                stringResource(
                    when {
                        !state.showError -> R.string.welcome_why_help
                        state.goals.isEmpty() -> R.string.welcome_why_error
                        else -> R.string.welcome_own_error
                    },
                ),
            error = state.showError,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.welcome_why_count, state.goals.size, MAX_GOALS_SHOWN),
            style = Chooser.label(chosen = state.goals.isNotEmpty()),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Spacer(Modifier.size(Spacing.s))
    // Compact rows with a square box: up to three, the Other row opens its field right under it.
    Column(modifier = Modifier.selectableGroup()) {
        Goal.entries.filter { it != Goal.Other }.forEach { goal ->
            ChoiceListRow(
                label = stringResource(goal.label),
                chosen = goal in state.goals,
                multiple = true,
                onClick = { viewModel.toggleGoal(goal) },
                icon = goal.icon,
                dimmed = atLimit && goal !in state.goals,
            )
        }
        ChoiceListRow(
            label = stringResource(Goal.Other.label),
            chosen = Goal.Other in state.goals,
            multiple = true,
            onClick = { viewModel.toggleGoal(Goal.Other) },
            icon = Goal.Other.icon,
            dimmed = atLimit && Goal.Other !in state.goals,
        )
        if (Goal.Other in state.goals) {
            OtherField(
                value = state.otherGoal,
                onChange = viewModel::onOtherGoalChange,
                label = stringResource(R.string.welcome_other_label),
                max = MAX_OTHER_SHOWN,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
    }
}

private const val MAX_GOALS_SHOWN = 3
private const val MAX_OTHER_SHOWN = 40

/** The field that opens inside a ticked "Other" tile: it takes focus, shows a count, and Done closes the keyboard. */
@Composable
internal fun OtherField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    max: Int,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = { Text(stringResource(R.string.welcome_other_count, value.length, max)) },
        singleLine = true,
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        shape = MaterialTheme.shapes.medium,
        colors = neutralFieldColors(),
        modifier = modifier.fillMaxWidth().focusRequester(focus),
    )
}

/** Tiles in two equal columns inside the page margins; a lone last tile takes one column, never the whole row. */
@Composable
internal fun <T> TileGrid(
    items: List<T>,
    cell: @Composable (T, Modifier) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Chooser.TileGap)) {
        items.chunked(2).forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Chooser.TileGap),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            ) {
                row.forEach { item -> cell(item, Modifier.weight(1f).fillMaxHeight()) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WorkStep(
    eyebrow: String,
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
) {
    StepHeader(eyebrow, stringResource(R.string.welcome_work_title), null)
    ChooserHelper(
        text =
            stringResource(
                when {
                    !state.showError -> R.string.welcome_work_help
                    state.workElse -> R.string.welcome_own_error
                    else -> R.string.welcome_choose_error
                },
            ),
        error = state.showError,
    )
    Spacer(Modifier.size(Spacing.s))
    // One tick: the eight fields, then "Something else…", which opens the field for the learner's own words.
    Column(modifier = Modifier.selectableGroup()) {
        WorkField.entries.forEach { field ->
            ChoiceListRow(
                label = stringResource(field.label),
                chosen = !state.workElse && state.work.equals(field.value, ignoreCase = true),
                multiple = false,
                onClick = { viewModel.pickWork(field) },
                icon = field.icon,
            )
        }
        ChoiceListRow(
            label = stringResource(R.string.welcome_work_else),
            chosen = state.workElse,
            multiple = false,
            onClick = viewModel::toggleWorkElse,
            icon = R.drawable.ic_pencil_simple,
        )
        if (state.workElse) {
            OtherField(
                value = state.work,
                onChange = viewModel::onWorkChange,
                label = stringResource(R.string.welcome_work_label),
                max = MAX_OTHER_SHOWN,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun LevelStep(
    eyebrow: String,
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
) {
    StepHeader(
        eyebrow,
        stringResource(R.string.welcome_level_title),
        stringResource(R.string.welcome_level_help, tutorName()),
    )
    if (state.showError) ChooserHelper(stringResource(R.string.welcome_choose_error), error = true)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        LevelChoice.entries.forEachIndexed { index, choice ->
            ChoiceTile(
                selected = state.level == choice.level,
                label = stringResource(choice.title),
                text = stringResource(choice.text),
                onClick = { viewModel.pickLevel(choice.level) },
                modifier = Modifier.defaultMinSize(minHeight = 84.dp),
                leading = { LevelBars(lit = index + 1) },
                error = state.showError,
            )
        }
    }
}

@Composable
private fun AgeStep(
    eyebrow: String,
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
) {
    StepHeader(
        eyebrow,
        stringResource(R.string.welcome_age_title),
        stringResource(R.string.welcome_age_help, tutorName()),
    )
    if (state.showError) ChooserHelper(stringResource(R.string.welcome_choose_error), error = true)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        AgeChoice.entries.forEach { choice ->
            ChoiceTile(
                selected = state.age == choice.group,
                label = stringResource(choice.label),
                onClick = { viewModel.pickAge(choice.group) },
                error = state.showError,
            )
        }
    }
}
