package io.github.jithinspace.englishtutor.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.SummaryStatus
import io.github.jithinspace.englishtutor.data.summary.LateSummary
import io.github.jithinspace.englishtutor.data.summary.SummarySource
import io.github.jithinspace.englishtutor.data.summary.WaitingSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** What Progress and the late summary page know about a summary the learner did not wait for (#291, #293). */
sealed interface LateState {
    data object None : LateState

    data object Pending : LateState

    data object Failed : LateState

    data class Ready(
        val summary: SessionSummary,
        val minutes: Int,
    ) : LateState
}

@HiltViewModel
class LateSummaryViewModel
    @Inject
    constructor(
        private val late: LateSummary,
        private val source: SummarySource,
    ) : ViewModel() {
        private val _state = MutableStateFlow<LateState>(LateState.None)
        val state: StateFlow<LateState> = _state.asStateFlow()
        private var job: Job? = null

        /** The learner left the Preparing page before the summary came: remember the talk. */
        fun keepWaiting(
            sessionId: String,
            minutes: Int,
        ) {
            // The learner is leaving this page: the write must finish even when this ViewModel is cleared first.
            viewModelScope.launch {
                withContext(
                    NonCancellable,
                ) { late.keepWaiting(WaitingSummary(sessionId, minutes)) }
            }
        }

        /** Looks at the saved talk now and, while it is still being made, again every few seconds. */
        fun check() {
            job?.cancel()
            job =
                viewModelScope.launch {
                    val waiting = late.waiting.first()
                    if (waiting == null) {
                        _state.value = LateState.None
                    } else {
                        follow(waiting)
                    }
                }
        }

        private suspend fun follow(waiting: WaitingSummary) {
            var misses = 0
            while (true) {
                when (val answer = source.status(waiting.sessionId)) {
                    is Outcome.Success ->
                        when (val status = answer.value) {
                            is SummaryStatus.Ready -> {
                                _state.value = LateState.Ready(status.summary, waiting.minutes)
                                return
                            }
                            SummaryStatus.Failed -> {
                                _state.value = LateState.Failed
                                return
                            }
                            SummaryStatus.Pending -> {
                                misses = 0
                                _state.value = LateState.Pending
                            }
                        }
                    is Outcome.Failure -> {
                        misses++
                        // Nothing to say while the network is away: the card shows only what is known.
                        if (misses >= MAX_MISSES) return
                    }
                }
                delay(POLL_MILLIS)
            }
        }

        /** After a failed preparation: asks the server again, then watches as before. */
        fun retry() {
            val current = _state.value
            if (current !is LateState.Failed) return
            _state.value = LateState.Pending
            job?.cancel()
            job =
                viewModelScope.launch {
                    val waiting = late.waiting.first() ?: return@launch
                    source.retry(waiting.sessionId)
                    follow(waiting)
                }
        }

        /** The learner has read it (or does not want it): the card goes away. */
        fun done() {
            job?.cancel()
            _state.value = LateState.None
            viewModelScope.launch { late.clear() }
        }

        /** Progress left the screen: stop asking. */
        fun stop() {
            job?.cancel()
        }

        private companion object {
            const val POLL_MILLIS = 5_000L
            const val MAX_MISSES = 3
        }
    }
