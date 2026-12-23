package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Correction

/** One line of the conversation list on the Practice screen, ready to draw. */
internal sealed interface TranscriptRow {
    val key: String

    /** The tutor is getting ready: nothing has been said yet. */
    data object Preparing : TranscriptRow {
        override val key = "preparing"
    }

    /**
     * Something the tutor said. [text] is only the words spoken so far while a streamed reply plays. [latest] rows are
     * the big question in focus; earlier ones are small and muted.
     */
    data class Lily(
        val id: Long,
        val text: String,
        val latest: Boolean,
        val replayable: Boolean,
        val playing: Boolean,
    ) : TranscriptRow {
        override val key = "lily-$id"
    }

    /** What the learner said, with the one quiet correction (when it is time to show it). */
    data class Learner(
        val id: Long,
        val text: String,
        val correction: Correction?,
        val latest: Boolean,
    ) : TranscriptRow {
        override val key = "learner-$id"
    }

    data class Topic(
        val id: Long,
        val topic: String,
    ) : TranscriptRow {
        override val key = "topic-$id"
    }
}

private const val LIVE_TEXT_ID = -1L

/**
 * The conversation as a list, oldest first, newest last. A streamed reply shows its words sentence by sentence as
 * they are spoken, never ahead of the voice. The correction under the learner's latest words waits until the
 * tutor has finished speaking; nothing else is hidden.
 */
internal fun transcriptRows(state: ConversationUiState): List<TranscriptRow> {
    val messages =
        if (state.liveText != null && state.question == null) {
            // The words arrive before the message is in the list.
            state.messages + ChatMessage.Tutor(LIVE_TEXT_ID, state.liveText, null)
        } else {
            state.messages
        }
    val latestTutorId = messages.lastOrNull { it is ChatMessage.Tutor }?.id
    val latestLearnerId = messages.lastOrNull { it is ChatMessage.Learner }?.id
    if (latestTutorId == null) return listOf(TranscriptRow.Preparing)
    return messages.map { message ->
        when (message) {
            is ChatMessage.Tutor -> {
                val latest = message.id == latestTutorId
                val live = latest && state.liveText != null
                TranscriptRow.Lily(
                    id = message.id,
                    text = if (live) state.liveText.orEmpty() else message.text,
                    latest = latest,
                    replayable = latest && message.audio != null && !live,
                    playing = state.playingMessageId == message.id,
                )
            }
            is ChatMessage.Learner -> {
                val latest = message.id == latestLearnerId
                val waiting = latest && state.playingMessageId != null
                TranscriptRow.Learner(
                    id = message.id,
                    text = message.transcript,
                    correction = if (waiting) null else message.corrections.firstOrNull(),
                    latest = latest,
                )
            }
            is ChatMessage.TopicChange -> TranscriptRow.Topic(message.id, message.topic)
        }
    }
}
