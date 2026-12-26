package io.github.jithinspace.englishtutor.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.profile.Level
import io.github.jithinspace.englishtutor.data.profile.Strictness
import io.github.jithinspace.englishtutor.ui.components.ChoiceSwitcher
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.ExplainButton
import io.github.jithinspace.englishtutor.ui.components.ExplainLine
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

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
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Spacing.backStart)) {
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
        EdgeTextButton(onClick = onRetry) {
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
            enabled = !state.saving && soundIsAcceptable(state.nameSound),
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
            stringResource(R.string.profile_intro),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Field(R.string.profile_name, state.displayName, MAX_NAME_CHARS) { text ->
            viewModel.hearing.reset()
            viewModel.edit { it.copy(displayName = text) }
        }
        val hearing by viewModel.hearing.state.collectAsStateWithLifecycle()
        NameSoundField(
            name = state.displayName,
            sound = state.nameSound,
            hearing = hearing,
            onSoundChange = { text ->
                viewModel.hearing.reset()
                viewModel.edit { it.copy(nameSound = text.take(MAX_NAME_CHARS)) }
            },
            onHear = viewModel.hearing::hear,
        )
        Field(R.string.profile_tutor_name, state.tutorName, MAX_NAME_CHARS) { text ->
            viewModel.edit { it.copy(tutorName = text) }
        }
        ProfileChoiceRows(state, viewModel)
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

/** One choice out of three, as a switcher; tap the chosen part again to clear it. [help] is the "?" after the title. */
@Composable
private fun <T> ChoiceGroup(
    title: String,
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    help: @Composable () -> Unit,
    onChoose: (T) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title.uppercase(),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            help()
        }
        ChoiceSwitcher(
            options = options.map { label(it) },
            selected = options.indexOf(selected).takeIf { it >= 0 },
            onSelect = { onChoose(options[it]) },
        )
    }
}

@Composable
private fun ProfileChoiceRows(
    state: ProfileUiState,
    viewModel: ProfileViewModel,
) {
    ChoiceGroup(
        title = stringResource(R.string.profile_level),
        options = Level.entries,
        selected = state.level,
        label = { stringResource(levelLabel(it)) },
        help = {
            ExplainButton(
                description = stringResource(R.string.profile_explain_level),
                title = stringResource(R.string.profile_level),
                lines =
                    Level.entries.map {
                        ExplainLine(stringResource(levelLabel(it)), stringResource(levelText(it)), it == state.level)
                    },
            )
        },
    ) { choice -> viewModel.edit { it.copy(level = if (it.level == choice) null else choice) } }
    val strictTitle = stringResource(R.string.profile_strictness_for, tutorName())
    ChoiceGroup(
        title = strictTitle,
        options = Strictness.entries,
        selected = state.strictness,
        label = { stringResource(strictnessLabel(it)) },
        help = {
            ExplainButton(
                description = stringResource(R.string.profile_explain_corrections),
                title = strictTitle,
                lines =
                    Strictness.entries.map {
                        ExplainLine(
                            stringResource(strictnessLabel(it)),
                            stringResource(strictnessText(it), tutorName()),
                            it == state.strictness,
                        )
                    },
            )
        },
    ) { choice -> viewModel.edit { it.copy(strictness = if (it.strictness == choice) null else choice) } }
    ProfileListRows(state, viewModel)
    ChoiceGroup(
        title = stringResource(R.string.profile_target),
        options = DAILY_TARGETS,
        selected = state.dailyTargetMinutes,
        label = { stringResource(R.string.profile_minutes, it) },
        help = {
            ExplainButton(
                description = stringResource(R.string.profile_explain_target),
                title = stringResource(R.string.profile_target),
                body = stringResource(R.string.profile_target_text),
            )
        },
    ) { choice ->
        viewModel.edit {
            it.copy(
                dailyTargetMinutes =
                    if (it.dailyTargetMinutes ==
                        choice
                    ) {
                        null
                    } else {
                        choice
                    },
            )
        }
    }
}

private enum class ProfileList { Goals, Work, Language, Interests }

/** The four rows that show what was chosen and open the welcome's own lists in a window. */
@Composable
private fun ProfileListRows(
    state: ProfileUiState,
    viewModel: ProfileViewModel,
) {
    var open by remember { mutableStateOf<ProfileList?>(null) }
    Column {
        ProfileRow(stringResource(R.string.profile_goals), state.goals) { open = ProfileList.Goals }
        ProfileRow(stringResource(R.string.profile_job), state.jobDomain) { open = ProfileList.Work }
        ProfileRow(stringResource(R.string.profile_language), state.nativeLanguage) { open = ProfileList.Language }
        ProfileRow(stringResource(R.string.profile_interests), state.interestsText) { open = ProfileList.Interests }
    }
    val close = { open = null }
    when (open) {
        ProfileList.Goals -> GoalsSheet(state.goals, { text -> viewModel.edit { it.copy(goals = text) } }, close)
        ProfileList.Work -> WorkSheet(state.jobDomain, { text -> viewModel.edit { it.copy(jobDomain = text) } }, close)
        ProfileList.Language ->
            LanguageSheet(state.nativeLanguage, { text -> viewModel.edit { it.copy(nativeLanguage = text) } }, close)
        ProfileList.Interests ->
            InterestsSheet(state.interestsText, { text -> viewModel.edit { it.copy(interestsText = text) } }, close)
        null -> Unit
    }
}

/** A row of the profile: the small label, the saved words under it (or "Not chosen"), and a chevron. */
@Composable
private fun ProfileRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        onClick = onClick,
                    ).padding(vertical = 10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    value.ifBlank { stringResource(R.string.profile_not_chosen) },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Icon(
                painterResource(R.drawable.ic_caret_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun levelText(level: Level): Int =
    when (level) {
        Level.Beginner -> R.string.profile_level_beginner_text
        Level.Intermediate -> R.string.profile_level_intermediate_text
        Level.Advanced -> R.string.profile_level_advanced_text
    }

private fun strictnessText(strictness: Strictness): Int =
    when (strictness) {
        Strictness.Gentle -> R.string.profile_strict_gentle_text
        Strictness.Normal -> R.string.profile_strict_normal_text
        Strictness.Strict -> R.string.profile_strict_strict_text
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
