package io.github.jithinspace.englishtutor.ui.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.auth.JoinProblem
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** "Checking your invite…", or the reason joining failed, in plain words. The code is never shown back. */
@Composable
internal fun JoinBanner(state: ConnectUiState) {
    val status = state.status
    val text =
        when {
            status is JoinStatus.Checking ->
                stringResource(if (status.slow) R.string.join_still_checking else R.string.join_status_checking)
            status is JoinStatus.Failed && status.problem == JoinProblem.TooManyTries ->
                if (state.cooldownSeconds >
                    0
                ) {
                    waitText(state.cooldownSeconds)
                } else {
                    stringResource(R.string.join_error_too_many)
                }
            status is JoinStatus.Failed -> stringResource(messageRes(status.problem), codeOf(status.problem))
            else -> return
        }
    val notMistake = status is JoinStatus.Failed && status.problem == JoinProblem.TooManyTries
    val color =
        if (status is JoinStatus.Failed &&
            !notMistake
        ) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        if (status is JoinStatus.Failed) {
            Icon(
                painterResource(R.drawable.ic_info),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(text, style = SecondaryStyle, color = color)
    }
}

@Composable
private fun waitText(seconds: Int): String =
    if (seconds > 0) {
        stringResource(R.string.join_wait, seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)
    } else {
        ""
    }

private fun codeOf(problem: JoinProblem): Int = (problem as? JoinProblem.Server)?.code ?: 0

private fun messageRes(problem: JoinProblem): Int =
    when (problem) {
        JoinProblem.WrongCode -> R.string.join_error_code
        JoinProblem.Expired -> R.string.join_error_expired
        JoinProblem.Disabled -> R.string.join_error_disabled
        JoinProblem.TooManyTries -> R.string.join_error_too_many
        JoinProblem.Offline -> R.string.join_error_offline
        JoinProblem.WrongAddress -> R.string.join_error_address
        JoinProblem.Timeout -> R.string.join_error_timeout
        JoinProblem.CouldNotSave -> R.string.join_error_save
        is JoinProblem.Server -> R.string.join_error_server
    }

private const val SECONDS_PER_MINUTE = 60
