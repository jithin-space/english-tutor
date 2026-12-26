package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.ExplainButton
import io.github.jithinspace.englishtutor.ui.theme.tutorName

/** "Faster replies ?": the tutor starts speaking while the answer is still being written. On unless switched off. */
@Composable
internal fun EarlyRepliesRow(viewModel: EarlyRepliesViewModel = hiltViewModel()) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val label = stringResource(R.string.settings_early_replies)
    SwitchRow(label, enabled, viewModel::set) {
        ExplainButton(
            description = stringResource(R.string.settings_explain, label),
            title = label,
            body = stringResource(R.string.settings_early_replies_help, tutorName()),
        )
    }
}

/** "Listen first ?" (#256): the tutor's words stay hidden in a talk until "Show words" is tapped. */
@Composable
internal fun ListenFirstRow(viewModel: ListenFirstViewModel = hiltViewModel()) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val label = stringResource(R.string.settings_listen_first)
    SwitchRow(label, enabled, viewModel::set) {
        ExplainButton(
            description = stringResource(R.string.settings_explain, label),
            title = label,
            body = stringResource(R.string.settings_listen_first_hint, tutorName()),
        )
    }
}

/** "Wording tips ?": not shown until the server says which it is (an older server has no such switch). */
@Composable
internal fun WordingTipsRow(viewModel: WordingTipsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val enabled = state.enabled ?: return
    val label = stringResource(R.string.settings_wording_tips)
    SwitchRow(label, enabled, viewModel::set) {
        ExplainButton(
            description = stringResource(R.string.settings_explain, label),
            title = label,
            body =
                stringResource(
                    if (state.failed) R.string.settings_wording_tips_failed else R.string.settings_wording_tips_hint,
                    tutorName(),
                ),
        )
    }
}
