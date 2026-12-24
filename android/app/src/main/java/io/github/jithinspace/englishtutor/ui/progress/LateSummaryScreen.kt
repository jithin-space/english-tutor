package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.conversation.SummaryPanel
import io.github.jithinspace.englishtutor.ui.conversation.TipActions
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackViewModel
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * A summary that came after the learner had gone to Home (#293), opened from Progress. It shows the same page as at
 * the end of a talk, without the wording tip's buttons (the talk is over). "Done" removes the card from Progress.
 */
@Composable
fun LateSummaryScreen(
    onBack: () -> Unit,
    viewModel: LateSummaryViewModel = hiltViewModel(),
    feedback: FeedbackViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.check() }
    val ready = state as? LateState.Ready
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(horizontal = Spacing.page),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        EdgeTextButton(onClick = onBack) {
            Text(
                stringResource(R.string.late_summary_back),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (ready == null) {
            Text(stringResource(R.string.late_summary_pending), style = MaterialTheme.typography.titleMedium)
        } else {
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SummaryPanel(
                    summary = ready.summary.copy(toneTip = null),
                    minutes = ready.minutes,
                    week = emptyList(),
                    sessionId = null,
                    feedback = feedback,
                    tip = TipActions(answer = null, problem = false, onNotForMe = {}, onPractise = {}),
                )
            }
            PrimaryButton(
                text = stringResource(R.string.late_summary_done),
                onClick = {
                    feedback.onLeave()
                    viewModel.done()
                    onBack()
                },
                modifier = Modifier.padding(bottom = Spacing.m),
            )
        }
    }
}
