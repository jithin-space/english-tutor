package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Correction
import io.github.jithinspace.englishtutor.data.ReplyAudio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptRowTest {
    private val audio = ReplyAudio(ByteArray(1), "audio/mpeg")
    private val went = Correction(original = "go", corrected = "went", explanation = "")

    private fun tutor(
        id: Long,
        text: String,
        withAudio: Boolean = false,
    ) = ChatMessage.Tutor(id, text, if (withAudio) audio else null)

    private fun learner(
        id: Long,
        text: String,
        corrections: List<Correction> = emptyList(),
    ) = ChatMessage.Learner(id, text, corrections)

    private fun state(
        messages: List<ChatMessage>,
        liveText: String? = null,
        playing: Long? = null,
    ) = ConversationUiState(
        phase = Phase.Active,
        messages = messages,
        liveText = liveText,
        playingMessageId = playing,
    )

    @Test
    fun `before anything is said the tutor is getting ready`() {
        assertEquals(listOf(TranscriptRow.Preparing), transcriptRows(state(emptyList())))
    }

    @Test
    fun `the conversation is listed oldest first and only the last Lily line is the latest`() {
        val rows =
            transcriptRows(
                state(listOf(tutor(1, "Hi!"), learner(2, "Yesterday I go", listOf(went)), tutor(3, "Where?"))),
            )

        assertEquals(listOf("lily-1", "learner-2", "lily-3"), rows.map { it.key })
        assertFalse((rows[0] as TranscriptRow.Lily).latest)
        assertTrue((rows[2] as TranscriptRow.Lily).latest)
        assertEquals(went, (rows[1] as TranscriptRow.Learner).correction)
    }

    @Test
    fun `a streamed reply shows only the words spoken so far, and cannot be replayed yet`() {
        val rows = transcriptRows(state(listOf(tutor(1, "Hi! How are you?", withAudio = true)), liveText = "Hi!"))

        val lily = rows.single() as TranscriptRow.Lily
        assertEquals("Hi!", lily.text)
        assertFalse(lily.replayable)
    }

    @Test
    fun `words that arrive before the message is in the list still show`() {
        val rows = transcriptRows(state(emptyList(), liveText = "Hello"))

        assertEquals("Hello", (rows.single() as TranscriptRow.Lily).text)
    }

    @Test
    fun `the correction under the latest words waits until Lily has finished speaking`() {
        val messages = listOf(tutor(1, "Hi!"), learner(2, "I go", listOf(went)), tutor(3, "Where?", withAudio = true))

        val speaking = transcriptRows(state(messages, playing = 3)).filterIsInstance<TranscriptRow.Learner>().single()
        val quiet = transcriptRows(state(messages)).filterIsInstance<TranscriptRow.Learner>().single()

        assertNull(speaking.correction)
        assertEquals(went, quiet.correction)
    }

    @Test
    fun `only the latest Lily line with sound can be replayed`() {
        val rows =
            transcriptRows(state(listOf(tutor(1, "Hi!", withAudio = true), learner(2, "Hi"), tutor(3, "Why?", true))))
                .filterIsInstance<TranscriptRow.Lily>()

        assertEquals(listOf(false, true), rows.map { it.replayable })
    }
}
