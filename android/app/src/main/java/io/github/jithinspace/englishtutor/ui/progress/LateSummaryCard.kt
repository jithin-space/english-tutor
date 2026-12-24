package io.github.jithinspace.englishtutor.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * The summary of a talk the learner left before it was ready (conversation spec, "Ending"): still being made, ready
 * to read, or failed with "Try again". Nothing is shown when no summary is waiting.
 */
@Composable
internal fun LateSummaryCard(
    state: LateState,
    onRead: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title =
        when (state) {
            LateState.None -> return
            LateState.Pending -> R.string.late_summary_pending
            LateState.Failed -> R.string.late_summary_failed
            is LateState.Ready -> R.string.late_summary_ready
        }
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
            modifier = Modifier.padding(Spacing.m).semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(stringResource(title), style = RowTitleStyle)
            if (state == LateState.Pending) {
                Text(
                    stringResource(R.string.late_summary_pending_hint),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LateActions(state, onRead, onRetry, onDismiss)
        }
    }
}

@Composable
private fun LateActions(
    state: LateState,
    onRead: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (state) {
        is LateState.Ready -> LateAction(R.string.late_summary_read, onRead)
        LateState.Failed -> {
            LateAction(R.string.late_summary_retry, onRetry)
            LateAction(R.string.late_summary_dismiss, onDismiss)
        }
        else -> Unit
    }
}

@Composable
private fun LateAction(
    text: Int,
    onClick: () -> Unit,
) {
    EdgeTextButton(onClick = onClick) {
        Text(stringResource(text), fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
    }
}
