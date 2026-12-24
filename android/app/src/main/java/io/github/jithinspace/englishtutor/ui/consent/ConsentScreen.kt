package io.github.jithinspace.englishtutor.ui.consent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * The consent page (#114, #261). It shows the server's own words about what is kept and who sees it, and records the
 * version those words belong to; an older server without that page gets the old five-point page and its old version.
 * [withWelcome] is true when the questions follow, so the page is step 1 of the onboarding line. [onDone] runs once
 * the choice is saved. Back is the system Back: it leaves without saving anything.
 */
@Composable
fun ConsentScreen(
    onDone: () -> Unit,
    withWelcome: Boolean = true,
    viewModel: ConsentViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    when (val notice = state.notice) {
        is Notice.Current -> KeepsConsentPage(notice.keeps, state, viewModel, withWelcome)
        Notice.Legacy -> LegacyConsentPage(state, viewModel, withWelcome)
        Notice.Loading -> NoticeStatus(failed = false, onRetry = viewModel::load)
        Notice.Failed -> NoticeStatus(failed = true, onRetry = viewModel::load)
    }
}

/** Waiting for the notice's words, or the plain message when they could not be loaded. Nothing can be agreed to. */
@Composable
private fun NoticeStatus(
    failed: Boolean,
    onRetry: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page),
    ) {
        Spacer(Modifier.height(Spacing.m))
        ConsentTopRow(clip = null)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (failed) {
                Text(
                    stringResource(R.string.keeps_failed),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Spacer(Modifier.height(Spacing.m))
                OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.keeps_retry)) }
            } else {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.s))
                Text(stringResource(R.string.keeps_loading), style = SecondaryStyle)
            }
        }
    }
}
