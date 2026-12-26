package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.settings.TalkMode
import io.github.jithinspace.englishtutor.data.settings.ThemeChoice
import io.github.jithinspace.englishtutor.ui.components.PickSheet

/** "Theme": the value in use on the row; a tap opens Same as phone, Light, Dark. Applies at once. */
@Composable
internal fun ThemeRow(viewModel: DisplayPrefsViewModel = hiltViewModel()) {
    val current by viewModel.theme.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val options =
        listOf(
            ThemeChoice.System to stringResource(R.string.settings_theme_system),
            ThemeChoice.Light to stringResource(R.string.settings_theme_light),
            ThemeChoice.Dark to stringResource(R.string.settings_theme_dark),
        )
    val title = stringResource(R.string.settings_theme)
    ValueListRow(title, options.firstOrNull { it.first == current }?.second.orEmpty()) { open = true }
    if (open) PickSheet(title, options, current, viewModel::setTheme) { open = false }
}

/** "Talk button": the value in use on the row; a tap opens Tap or hold, Tap to start, Hold while you speak. */
@Composable
internal fun TalkModeRow(viewModel: DisplayPrefsViewModel = hiltViewModel()) {
    val current by viewModel.talkMode.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val options =
        listOf(
            TalkMode.Both to stringResource(R.string.settings_talk_both),
            TalkMode.Tap to stringResource(R.string.settings_talk_tap),
            TalkMode.Hold to stringResource(R.string.settings_talk_hold),
        )
    val title = stringResource(R.string.settings_talk_mode)
    ValueListRow(title, options.firstOrNull { it.first == current }?.second.orEmpty()) { open = true }
    if (open) PickSheet(title, options, current, viewModel::setTalkMode) { open = false }
}
