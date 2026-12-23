package io.github.jithinspace.englishtutor.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.settings.TalkMode
import io.github.jithinspace.englishtutor.data.settings.ThemeChoice
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** "Theme": Same as phone (default), Light or Dark. Applies at once. */
@Composable
internal fun ThemeRow(viewModel: DisplayPrefsViewModel = hiltViewModel()) {
    val current by viewModel.theme.collectAsStateWithLifecycle()
    ChoiceGroup(
        title = R.string.settings_theme,
        hint = null,
        options =
            listOf(
                ThemeChoice.System to R.string.settings_theme_system,
                ThemeChoice.Light to R.string.settings_theme_light,
                ThemeChoice.Dark to R.string.settings_theme_dark,
            ),
        selected = current,
        onSelect = viewModel::setTheme,
    )
}

/** "Talk button": Tap or hold (default), Tap only, or Hold only. */
@Composable
internal fun TalkModeRow(viewModel: DisplayPrefsViewModel = hiltViewModel()) {
    val current by viewModel.talkMode.collectAsStateWithLifecycle()
    ChoiceGroup(
        title = R.string.settings_talk_mode,
        hint = null,
        options =
            listOf(
                TalkMode.Both to R.string.settings_talk_both,
                TalkMode.Tap to R.string.settings_talk_tap,
                TalkMode.Hold to R.string.settings_talk_hold,
            ),
        selected = current,
        onSelect = viewModel::setTalkMode,
    )
}

@Composable
private fun <T> ChoiceGroup(
    @StringRes title: Int,
    @StringRes hint: Int?,
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(modifier = Modifier.padding(top = Spacing.s).selectableGroup()) {
        Text(stringResource(title), style = RowTitleStyle)
        if (hint != null) {
            Text(stringResource(hint), style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        options.forEach { (value, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = value == selected,
                            role = Role.RadioButton,
                            onClick = { onSelect(value) },
                        ),
            ) {
                RadioButton(
                    selected = value == selected,
                    onClick = null,
                    colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.onSurface),
                )
                Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
