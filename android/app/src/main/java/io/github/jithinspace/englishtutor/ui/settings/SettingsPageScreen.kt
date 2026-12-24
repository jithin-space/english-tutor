package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** One of the four short Settings pages: Back, the title, and the rows that belong to it. */
@Composable
fun SettingsPageScreen(
    page: SettingsPage,
    actions: SettingsPageActions,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.page),
    ) {
        EdgeTextButton(onClick = actions.onBack, modifier = Modifier.padding(top = Spacing.s)) {
            Icon(
                painterResource(R.drawable.ic_arrow_left),
                contentDescription = null,
                modifier = Modifier.padding(end = 6.dp),
            )
            Text(stringResource(R.string.welcome_back), style = SecondaryStyle)
        }
        Text(
            stringResource(page.title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(vertical = Spacing.l).semantics { heading() },
        )
        when (page) {
            SettingsPage.Practice -> PracticeRows()
            SettingsPage.Look -> LookRows()
            SettingsPage.Data -> DataRows(actions.onSignedOut)
            SettingsPage.Feedback -> FeedbackRows(actions)
        }
        Spacer(Modifier.height(Spacing.xl))
    }
}

@Composable
private fun PracticeRows() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    TalkModeRow()
    EarlyRepliesRow()
    ListenFirstRow()
    WordingTipsRow()
}

@Composable
private fun LookRows() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    LilySpeaksRow()
    ThemeRow()
}

@Composable
private fun DataRows(onSignedOut: () -> Unit) {
    Text(
        stringResource(R.string.settings_data_intro),
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = Spacing.m),
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    DataSection(onErased = onSignedOut)
}

@Composable
private fun FeedbackRows(actions: SettingsPageActions) {
    val account by hiltViewModel<AccountViewModel>().state.collectAsStateWithLifecycle()
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    LinkRow(R.drawable.ic_chat_text, stringResource(R.string.settings_send_feedback), actions.onOpenFeedback)
    LinkRow(R.drawable.ic_eye, stringResource(R.string.keeps_title), actions.onOpenKeeps)
    AboutSection(
        advancedAvailable = account.loaded && account.displayName.isNullOrBlank(),
        onOpenAdvanced = actions.onOpenAdvanced,
        onScanNewCode = actions.onScanNewCode,
    )
}
