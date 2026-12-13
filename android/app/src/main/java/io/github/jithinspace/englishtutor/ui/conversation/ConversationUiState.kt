package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Correction
import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.TutorError

enum class Phase { Idle, Starting, Active, Ending, Ended }

sealed interface ChatMessage {
    val id: Long

    data class Tutor(
        override val id: Long,
        val text: String,
        val audio: ReplyAudio?,
    ) : ChatMessage

    data class Learner(
        override val id: Long,
        val transcript: String,
        val corrections: List<Correction>,
    ) : ChatMessage
}

/** Short hints that are not server errors. */
enum class Notice { TooShort, MicPermissionDenied, MicUnavailable }

/** What "Retry" does after a failure. */
enum class RetryAction { StartSession, SendTurn, EndSession }

data class ConversationUiState(
    val isConfigured: Boolean = true,
    val phase: Phase = Phase.Idle,
    val messages: List<ChatMessage> = emptyList(),
    val isRecording: Boolean = false,
    val isSending: Boolean = false,
    val playingMessageId: Long? = null,
    val error: TutorError? = null,
    val retryAction: RetryAction? = null,
    val notice: Notice? = null,
    val summary: SessionSummary? = null,
    /** The corrected sentence the learner chose to repeat; shown in the status line until they speak. */
    val sayAgain: String? = null,
    /** True when a turn has been waiting a long time, so the status line can mention the network. */
    val slowNetwork: Boolean = false,
) {
    /** The tutor's latest words: the question in focus. */
    val question: ChatMessage.Tutor? get() = messages.lastOrNull { it is ChatMessage.Tutor } as? ChatMessage.Tutor

    /** The learner's latest sentence, with its correction notes. */
    val yourWords: ChatMessage.Learner?
        get() = messages.lastOrNull { it is ChatMessage.Learner } as? ChatMessage.Learner

    /** Everything before the exchange in focus, oldest first. */
    val earlier: List<ChatMessage> get() = messages.filter { it !== question && it !== yourWords }

    val canTalk: Boolean
        get() = phase == Phase.Active && !isSending
}
