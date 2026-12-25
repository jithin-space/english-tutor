package io.github.jithinspace.englishtutor.ui.consent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.consent.Keeps
import io.github.jithinspace.englishtutor.ui.settings.DataHost
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * Settings > "What Lilibo keeps" (#261): the same plain text as the consent page, any time, without the consent bar.
 * At the end two plain links: "Export everything" and "Erase everything" (which asks for the typed word first).
 * Reading changes nothing; only those two links do something, and only after the person taps them.
 */
@Composable
fun KeepsScreen(
    onBack: () -> Unit,
    onErased: () -> Unit,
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
            KeepsTitle()
            Spacer(Modifier.height(TitleGap))
            when (val loaded = state) {
                is KeepsState.Loaded -> KeepsBody(loaded.keeps, onErased)
                KeepsState.Loading -> LoadingLine()
                KeepsState.Failed -> FailedLine(onRetry = viewModel::load)
            }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

@Composable
private fun KeepsBody(
    keeps: Keeps,
    onErased: () -> Unit,
) {
    KeepsText(keeps)
    Spacer(Modifier.height(Spacing.xl))
    DataHost(onErased) { actions ->
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xl)) {
            DataLink(R.string.keeps_export, MaterialTheme.colorScheme.onBackground, !actions.busy, actions.export)
            DataLink(R.string.keeps_erase, MaterialTheme.colorScheme.error, !actions.busy, actions.erase)
        }
    }
}

/** A plain underlined text link, 48 dp high to touch. */
@Composable
private fun DataLink(
    label: Int,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Text(
        stringResource(label),
        style = SecondaryStyle.copy(fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline),
        color = color,
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .wrapContentHeight(Alignment.CenterVertically),
    )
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
