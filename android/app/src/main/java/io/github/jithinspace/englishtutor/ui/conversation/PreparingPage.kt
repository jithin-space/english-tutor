package io.github.jithinspace.englishtutor.ui.conversation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.progress.LateSummaryViewModel
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * The page that fills the screen from the moment the session ends until the summary arrives (conversation spec,
 * "Ending"): Lily, one moving spinner (the server reports no progress, so no invented steps), "This can take a
 * little while." No talk behind it and no Back. After 20 s it says it takes longer and offers Go to Home (the
 * session is saved); on failure it offers Try again and Go to Home.
 */
@Composable
internal fun PreparingPage(
    viewModel: ConversationViewModel,
    onHome: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val late: LateSummaryViewModel = hiltViewModel()
    // No way back into the talk: the session has ended.
    BackHandler(enabled = true) {}
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l, Alignment.CenterVertically),
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {}
                .statusBarsPadding()
                .padding(horizontal = Spacing.page),
    ) {
        LilyFace(PAGE_FACE, animate = false)
        PreparingText(preparingStage(state))
        PreparingActions(
            preparingStage(state),
            onRetry = viewModel::retrySummary,
            onHome = {
                // The summary is still being made: Progress shows it when it is ready.
                viewModel.currentSessionId?.takeIf { state.summary == null }?.let {
                    late.keepWaiting(it, sessionMinutes(state.frozenElapsedMillis))
                }
                onHome()
            },
        )
    }
}

private val PAGE_FACE = 120.dp

@Composable
private fun PreparingText(stage: PreparingStage) {
    val title =
        when (stage) {
            PreparingStage.Failed -> R.string.preparing_failed_title
            PreparingStage.Slow -> R.string.preparing_slow_title
            PreparingStage.Waiting -> R.string.preparing_title
        }
    val body =
        when (stage) {
            PreparingStage.Failed -> R.string.preparing_failed_body
            PreparingStage.Slow -> R.string.preparing_slow_body
            PreparingStage.Waiting -> R.string.preparing_body
        }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.widthIn(max = 360.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(body),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (stage != PreparingStage.Failed) {
            CircularProgressIndicator(modifier = Modifier.padding(top = Spacing.m).size(32.dp), strokeWidth = 3.dp)
        }
    }
}

@Composable
private fun PreparingActions(
    stage: PreparingStage,
    onRetry: () -> Unit,
    onHome: () -> Unit,
) {
    if (stage == PreparingStage.Waiting) return
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (stage ==
            PreparingStage.Failed
        ) {
            PrimaryButton(text = stringResource(R.string.end_session_try_again), onClick = onRetry)
        }
        EdgeTextButton(onClick = onHome) {
            Text(
                stringResource(R.string.preparing_home),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
