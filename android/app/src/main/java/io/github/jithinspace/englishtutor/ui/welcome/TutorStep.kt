package io.github.jithinspace.englishtutor.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.ChoiceTile
import io.github.jithinspace.englishtutor.ui.components.Chooser
import io.github.jithinspace.englishtutor.ui.components.ChooserHelper
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.components.ONBOARDING_STEPS
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

/**
 * Step 3: the tutor's name (join-flow spec 4b and 10b). The face on the left, the title beside it follows the chosen
 * or typed name, four name tiles and "Something else" with its own field. The face and the voice do not change.
 */
@Composable
internal fun TutorStep(
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
) {
    val current = tutorName()
    val shown = state.tutor.trim().ifEmpty { current }
    val eyebrow = stringResource(R.string.welcome_eyebrow_tutor, WelcomeStep.Tutor.ordinal + 2, ONBOARDING_STEPS)
    Text(eyebrow.uppercase(), style = EyebrowStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.size(Spacing.s))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        LilyFace(size = 80.dp, animate = false)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.welcome_tutor_title, shown),
                style = DisplayStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.welcome_tutor_help),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.size(Spacing.l))
    TileGrid(TUTOR_NAMES) { name, cell ->
        ChoiceTile(
            selected = !state.tutorElse && shown.equals(name, ignoreCase = true),
            onClick = { viewModel.pickTutor(name) },
            label = name,
            modifier = cell,
        )
    }
    Spacer(Modifier.size(Chooser.TileGap))
    TutorElseTile(selected = state.tutorElse, state, viewModel, Modifier.fillMaxWidth())
    if (state.showError) {
        Spacer(Modifier.size(Spacing.s))
        ChooserHelper(stringResource(R.string.welcome_tutor_error), error = true)
    }
}

@Composable
private fun TutorElseTile(
    selected: Boolean,
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
    modifier: Modifier,
) {
    ChoiceTile(
        selected = selected,
        onClick = viewModel::toggleTutorElse,
        label = stringResource(R.string.welcome_work_else),
        modifier = modifier,
        icon = R.drawable.ic_pencil_simple,
        extra =
            if (selected) {
                {
                    OtherField(
                        value = state.tutor,
                        onChange = viewModel::onTutorChange,
                        label = stringResource(R.string.welcome_tutor_label),
                        max = MAX_TUTOR_NAME,
                    )
                }
            } else {
                null
            },
    )
}
