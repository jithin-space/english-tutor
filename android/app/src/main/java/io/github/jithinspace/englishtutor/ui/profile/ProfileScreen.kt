package io.github.jithinspace.englishtutor.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.profile.Level
import io.github.jithinspace.englishtutor.data.profile.Strictness
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private val ChipShape = RoundedCornerShape(percent = 50)

/**
 * "Your profile" (#111): what the tutor may use to fit the practice to the learner. It reads the whole profile first
 * and sends the whole profile on save, because the server clears any field that is left out.
 */
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = Spacing.s)) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_arrow_left), stringResource(R.string.profile_back))
            }
            Text(
                stringResource(R.string.profile_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
        }
        when {
            state.loaded -> ProfileForm(state, viewModel, Modifier.weight(1f))
            state.loadProblem != null -> LoadFailed(state.loadProblem, viewModel::load, Modifier.weight(1f))
            else ->
                Text(
                    stringResource(R.string.profile_loading),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Spacing.page).weight(1f),
                )
        }
        if (state.loaded) {
            SaveBar(state, onSave = viewModel::save)
        }
    }
}

@Composable
private fun LoadFailed(
    problem: ProfileProblem?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = modifier.padding(Spacing.page)) {
        Text(stringResource(problemText(problem)), style = SecondaryStyle)
        TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.profile_retry))
        }
    }
}

@Composable
private fun SaveBar(
    state: ProfileUiState,
    onSave: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier =
            Modifier
                .padding(horizontal = Spacing.page, vertical = Spacing.m)
                .navigationBarsPadding()
                .imePadding(),
    ) {
        val line =
            when {
                state.saveProblem != null -> stringResource(problemText(state.saveProblem))
                state.saved -> stringResource(R.string.profile_saved)
                else -> null
            }
        if (line != null) {
            Text(line, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PrimaryButton(
            text = stringResource(if (state.saving) R.string.profile_saving else R.string.profile_save),
            onClick = onSave,
            enabled = !state.saving,
        )
    }
}

private fun problemText(problem: ProfileProblem?): Int =
    when (problem) {
        ProfileProblem.Offline -> R.string.profile_error_offline
        ProfileProblem.Token -> R.string.profile_error_token
        else -> R.string.profile_error_other
    }

@Composable
private fun ProfileForm(
    state: ProfileUiState,
    viewModel: ProfileViewModel,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.page),
    ) {
        Spacer(Modifier.height(Spacing.s))
        Text(
            stringResource(R.string.profile_intro, tutorName()),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Field(R.string.profile_name, state.displayName, MAX_NAME_CHARS) { text ->
            viewModel.edit { it.copy(displayName = text) }
        }
        Field(R.string.profile_tutor_name, state.tutorName, MAX_NAME_CHARS) { text ->
            viewModel.edit { it.copy(tutorName = text) }
        }
        ChoiceGroup(
            title = R.string.profile_level,
            options = Level.entries,
            selected = state.level,
            label = { stringResource(levelLabel(it)) },
        ) { choice -> viewModel.edit { it.copy(level = if (it.level == choice) null else choice) } }
        ChoiceGroup(
            title = R.string.profile_strictness,
            options = Strictness.entries,
            selected = state.strictness,
            label = { stringResource(strictnessLabel(it)) },
        ) { choice -> viewModel.edit { it.copy(strictness = if (it.strictness == choice) null else choice) } }
        Field(R.string.profile_goals, state.goals, MAX_TEXT_CHARS) { text -> viewModel.edit { it.copy(goals = text) } }
        Field(R.string.profile_job, state.jobDomain, MAX_TEXT_CHARS) { text ->
            viewModel.edit { it.copy(jobDomain = text) }
        }
        Field(R.string.profile_language, state.nativeLanguage, MAX_NAME_CHARS) { text ->
            viewModel.edit { it.copy(nativeLanguage = text) }
        }
        Field(R.string.profile_interests, state.interestsText, MAX_INTERESTS * (MAX_INTEREST_CHARS + 2)) { text ->
            viewModel.edit { it.copy(interestsText = text) }
        }
        ChoiceGroup(
            title = R.string.profile_target,
            options = DAILY_TARGETS,
            selected = state.dailyTargetMinutes,
            label = { stringResource(R.string.profile_minutes, it) },
        ) { choice ->
            viewModel.edit { it.copy(dailyTargetMinutes = if (it.dailyTargetMinutes == choice) null else choice) }
        }
        Spacer(Modifier.height(Spacing.s))
    }
}

@Composable
private fun Field(
    label: Int,
    value: String,
    limit: Int,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(limit)) },
        label = { Text(stringResource(label)) },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** One choice out of a few, as pills with a check on the chosen one; tap it again to clear. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceGroup(
    title: Int,
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onChoose: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            stringResource(title).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                val border =
                    if (isSelected) {
                        BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    modifier =
                        Modifier
                            .heightIn(min = 48.dp)
                            .background(MaterialTheme.colorScheme.surface, ChipShape)
                            .border(border, ChipShape)
                            .clickable(role = Role.RadioButton) { onChoose(option) }
                            .semantics { this.selected = isSelected }
                            .padding(horizontal = Spacing.l, vertical = Spacing.s),
                ) {
                    if (isSelected) {
                        Icon(painterResource(R.drawable.ic_check), null, modifier = Modifier.size(16.dp))
                    }
                    Text(label(option), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private fun levelLabel(level: Level): Int =
    when (level) {
        Level.Beginner -> R.string.profile_level_beginner
        Level.Intermediate -> R.string.profile_level_intermediate
        Level.Advanced -> R.string.profile_level_advanced
    }

private fun strictnessLabel(strictness: Strictness): Int =
    when (strictness) {
        Strictness.Gentle -> R.string.profile_strict_gentle
        Strictness.Normal -> R.string.profile_strict_normal
        Strictness.Strict -> R.string.profile_strict_strict
    }
