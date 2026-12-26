package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** "Privacy and about": Back, the title, what Lilibo keeps, the version and the connection. */
@Composable
fun SettingsPageScreen(
    page: SettingsPage,
    actions: SettingsPageActions,
) {
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Spacing.backStart)) {
            IconButton(onClick = actions.onBack, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_arrow_left), stringResource(R.string.welcome_back))
            }
            Text(
                stringResource(page.title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.page),
        ) {
            AboutRows(actions)
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

@Composable
private fun AboutRows(actions: SettingsPageActions) {
    val account by hiltViewModel<AccountViewModel>().state.collectAsStateWithLifecycle()
    LinkRow(R.drawable.ic_eye, stringResource(R.string.keeps_title), actions.onOpenKeeps)
    AboutSection(
        advancedAvailable = account.loaded && account.displayName.isNullOrBlank(),
        onOpenAdvanced = actions.onOpenAdvanced,
        onScanNewCode = actions.onScanNewCode,
    )
}
