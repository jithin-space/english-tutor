package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import kotlinx.coroutines.delay

/** Marks the timer for tests: its text is hidden from the accessibility tree on purpose. */
internal const val TIMER_TAG = "session_timer"
private const val TICK_MILLIS = 1_000L
private const val SECONDS_PER_MINUTE = 60L

/**
 * The seconds to show: the time left when the session has a set length (it stops at 0:00 while the goodbye plays),
 * otherwise the time spent so far.
 */
internal fun timerSeconds(
    elapsedMillis: Long,
    sessionMinutes: Int?,
): Long {
    val elapsed = (elapsedMillis / TICK_MILLIS).coerceAtLeast(0L)
    return if (sessionMinutes == null) elapsed else (sessionMinutes * SECONDS_PER_MINUTE - elapsed).coerceAtLeast(0L)
}

/**
 * Session time, like 4:12, from the tutor's first greeting: the time left when the session has a set length, the
 * time spent otherwise. It stops when the session is ending.
 * TalkBack does not read it every second: the spoken description is only there when the learner focuses it.
 */
@Composable
internal fun SessionTimer(
    state: ConversationUiState,
    modifier: Modifier = Modifier,
) {
    val start = state.timerStartMillis
    if (start == null) {
        // Before her first words the chosen length shows quietly, so the bar is not empty and nothing moves later.
        val total = state.totalMinutes ?: return
        TimerText(
            total,
            0,
            MaterialTheme.colorScheme.onSurfaceVariant,
            modifier.clearAndSetSemantics {
                testTag =
                    TIMER_TAG
            },
        )
        return
    }
    val frozen = state.frozenElapsedMillis
    var now by remember(start) { mutableLongStateOf(monotonicMillis()) }
    LaunchedEffect(start, frozen) {
        while (frozen == null) {
            now = monotonicMillis()
            delay(TICK_MILLIS)
        }
    }
    val seconds = timerSeconds(frozen ?: (now - start), state.totalMinutes)
    val minutes = seconds / SECONDS_PER_MINUTE
    val rest = seconds % SECONDS_PER_MINUTE
    val spoken =
        stringResource(
            if (state.totalMinutes == null) R.string.session_time_spoken else R.string.session_time_left_spoken,
            minutes.toInt(),
            rest.toInt(),
        )
    if (state.timeUp) {
        TimerText(
            text = stringResource(R.string.time_up_label),
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                modifier.clearAndSetSemantics {
                    testTag = TIMER_TAG
                    contentDescription = spoken
                },
        )
    } else {
        TimerText(
            minutes.toInt(),
            rest.toInt(),
            MaterialTheme.colorScheme.onSurface,
            modifier.clearAndSetSemantics {
                testTag = TIMER_TAG
                contentDescription = spoken
            },
        )
    }
}

@Composable
private fun TimerText(
    minutes: Int,
    seconds: Int,
    color: Color,
    modifier: Modifier,
) = TimerText(stringResource(R.string.session_time, minutes, seconds), color, modifier)

/** Big enough to read at a glance: 30 sp, heavy, tabular figures so the digits do not jiggle. */
@Composable
private fun TimerText(
    text: String,
    color: Color,
    modifier: Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 30.sp, fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.ExtraBold,
        color = color,
        modifier = modifier,
    )
}
