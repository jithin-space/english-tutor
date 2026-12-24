package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.settings.TalkMode
import io.github.jithinspace.englishtutor.data.settings.ThemeChoice
import io.github.jithinspace.englishtutor.ui.components.ChoiceSheetRow
import io.github.jithinspace.englishtutor.ui.components.ChoiceSwitcher
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** "Theme": Same as phone (default), Light or Dark. Applies at once. */
@Composable
internal fun ThemeRow(viewModel: DisplayPrefsViewModel = hiltViewModel()) {
    val current by viewModel.theme.collectAsStateWithLifecycle()
    val options = listOf(ThemeChoice.System, ThemeChoice.Light, ThemeChoice.Dark)
    Column(modifier = Modifier.padding(top = Spacing.m)) {
        Text(stringResource(R.string.settings_theme), style = RowTitleStyle)
        Spacer(Modifier.height(Spacing.s))
        ChoiceSwitcher(
            options =
                listOf(
                    stringResource(R.string.settings_theme_system),
                    stringResource(R.string.settings_theme_light),
                    stringResource(R.string.settings_theme_dark),
                ),
            selected = options.indexOf(current),
            onSelect = { viewModel.setTheme(options[it]) },
        )
        Spacer(Modifier.height(Spacing.m))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** "Talk button": Tap or hold (default), Tap only, or Hold only. */
@Composable
internal fun TalkModeRow(viewModel: DisplayPrefsViewModel = hiltViewModel()) {
    val current by viewModel.talkMode.collectAsStateWithLifecycle()
    Column(modifier = Modifier.padding(top = Spacing.m)) {
        ChoiceSheetRow(
            label = stringResource(R.string.settings_talk_mode),
            options =
                listOf(
                    TalkMode.Both to stringResource(R.string.settings_talk_both),
                    TalkMode.Tap to stringResource(R.string.settings_talk_tap),
                    TalkMode.Hold to stringResource(R.string.settings_talk_hold),
                ),
            selected = current,
            onSelect = { choice -> choice?.let(viewModel::setTalkMode) },
        )
        Spacer(Modifier.height(Spacing.m))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
