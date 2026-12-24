package io.github.jithinspace.englishtutor.ui.consent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.consent.Keeps
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * Settings > "What Lilibo keeps" (#261): the same ten things and "Who sees it" as the consent page, any time, with
 * "See details" for the full sentences. Nothing here saves or changes anything.
 */
@Composable
fun KeepsScreen(
    onBack: () -> Unit,
    viewModel: KeepsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Spacing.backStart)) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_arrow_left), stringResource(R.string.feedback_back))
            }
        }
        Column(
            modifier =
                Modifier
                    .weight(
                        1f,
                    ).fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.page),
        ) {
            Text(
                stringResource(R.string.keeps_title),
                style = DisplayStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(Spacing.s))
            when (val loaded = state) {
                is KeepsState.Loaded -> KeepsBody(loaded.keeps)
                KeepsState.Loading -> LoadingLine()
                KeepsState.Failed -> FailedLine(onRetry = viewModel::load)
            }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

@Composable
private fun KeepsBody(keeps: Keeps) {
    var details by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            stringResource(R.string.keeps_subtitle, keeps.items.size),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        EdgeTextButton(onClick = { details = !details }) {
            Text(
                stringResource(if (details) R.string.keeps_hide_details else R.string.keeps_see_details),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    KeepsList(keeps, details)
    Spacer(Modifier.height(Spacing.m))
    WhoSeesAndAlways(keeps)
}

@Composable
private fun LoadingLine() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.keeps_loading), style = SecondaryStyle)
    }
}

@Composable
private fun FailedLine(onRetry: () -> Unit) {
    Text(
        stringResource(R.string.keeps_failed),
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Spacer(Modifier.height(Spacing.m))
    OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.keeps_retry)) }
}
