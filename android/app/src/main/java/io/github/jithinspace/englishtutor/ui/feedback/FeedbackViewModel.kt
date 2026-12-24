package io.github.jithinspace.englishtutor.ui.feedback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.feedback.FeedbackKind
import io.github.jithinspace.englishtutor.data.feedback.FeedbackRepository
import io.github.jithinspace.englishtutor.data.feedback.FeedbackResult
import io.github.jithinspace.englishtutor.data.feedback.FeedbackTopic
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class FeedbackStatus {
    /** The learner is still writing, or has not started. */
    Editing,
    Sending,
    Sent,

    /** Kept on the phone because the network or the server was not there; it goes out later. */
    Saved,
}

data class FeedbackUiState(
    val rating: Int? = null,
    val text: String = "",
    val kind: FeedbackKind = FeedbackKind.Other,
    /** What it is about; at most [MAX_FEEDBACK_TOPICS]. */
    val topics: Set<FeedbackTopic> = emptySet(),
    val status: FeedbackStatus = FeedbackStatus.Editing,
)

internal const val MAX_FEEDBACK_CHARS = 1000
internal const val MIN_FEEDBACK_WORDS = 3
internal const val MAX_FEEDBACK_TOPICS = 3

/** True when there is enough to send: a rating, or a few words of text. */
internal fun isSendable(
    rating: Int?,
    text: String,
): Boolean {
    val words = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
    return rating != null || words >= MIN_FEEDBACK_WORDS
}

/**
 * The feedback form, for the Summary (with a rating) and for Settings (words only). It never blocks anything: a
 * send that cannot go through is kept on the phone and the learner is told so in a calm line (#71).
 */
@HiltViewModel
class FeedbackViewModel
    @Inject
    constructor(
        private val repository: FeedbackRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(FeedbackUiState())
        val state: StateFlow<FeedbackUiState> = _state.asStateFlow()

        private var sessionId: String? = null
        private var bound = false

        /** Starts a fresh form for this session (null: feedback outside a session). The same session keeps its form. */
        fun bind(sessionId: String?) {
            if (bound && this.sessionId == sessionId) return
            bound = true
            this.sessionId = sessionId
            _state.value = FeedbackUiState()
        }

        fun setRating(rating: Int) = edit { it.copy(rating = rating) }

        fun setText(text: String) = edit { it.copy(text = text.take(MAX_FEEDBACK_CHARS)) }

        fun setKind(kind: FeedbackKind) = edit { it.copy(kind = kind) }

        /** Chooses or un-chooses a topic; a fourth one is not taken (the page says "up to 3"). */
        fun toggleTopic(topic: FeedbackTopic) =
            edit {
                when {
                    topic in it.topics -> it.copy(topics = it.topics - topic)
                    it.topics.size >= MAX_FEEDBACK_TOPICS -> it
                    else -> it.copy(topics = it.topics + topic)
                }
            }

        /** Text from the speech recogniser is added after what is there, and the learner can still edit it all. */
        fun appendDictation(spoken: String) = edit { it.copy(text = (it.text.trim() + " " + spoken.trim()).trim()) }

        fun canSend(): Boolean = _state.value.let { isSendable(it.rating, it.text) }

        fun send() {
            val current = _state.value
            val busy = current.status == FeedbackStatus.Sending || current.status == FeedbackStatus.Sent
            if (busy || !canSend()) return
            _state.update { it.copy(status = FeedbackStatus.Sending) }
            viewModelScope.launch {
                // Finishes even if the learner leaves the screen: the form is not worth losing.
                val result =
                    withContext(NonCancellable) {
                        repository.submit(
                            sessionId,
                            current.rating,
                            current.text,
                            current.kind,
                            current.topics.toList(),
                        )
                    }
                val status = if (result == FeedbackResult.Sent) FeedbackStatus.Sent else FeedbackStatus.Saved
                _state.update { it.copy(status = status) }
            }
        }

        /** "Send now" after "Saved on this phone". */
        fun sendNow() {
            if (_state.value.status != FeedbackStatus.Saved) return
            _state.update { it.copy(status = FeedbackStatus.Sending) }
            viewModelScope.launch {
                val left =
                    withContext(NonCancellable) {
                        repository.flush()
                        repository.pending.first()
                    }
                _state.update { it.copy(status = if (left == 0) FeedbackStatus.Sent else FeedbackStatus.Saved) }
            }
        }

        /** Leaving the Summary sends a rating the learner tapped but did not send; nothing is stored otherwise. */
        fun onLeave() {
            val current = _state.value
            if (sessionId != null && current.rating != null && current.status == FeedbackStatus.Editing) send()
        }

        private fun edit(change: (FeedbackUiState) -> FeedbackUiState) {
            _state.update { if (it.status.isEditable()) change(it) else it }
        }
    }

private fun FeedbackStatus.isEditable() = this == FeedbackStatus.Editing || this == FeedbackStatus.Saved
