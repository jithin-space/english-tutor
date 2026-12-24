package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.ConversationDetailDto
import io.github.jithinspace.englishtutor.data.api.ConversationDto
import io.github.jithinspace.englishtutor.data.api.ConversationListDto
import io.github.jithinspace.englishtutor.data.api.ConversationMessageDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** GET /conversations as the app reads it (#304). */
class ConversationMappingTest {
    private val dto =
        ConversationDto(
            id = "a1",
            title = "Job interview",
            startedAt = "2026-12-24T10:00:00Z",
            minutes = 6.5,
            learnerShare = 44,
            stoppedHalfway = true,
            lastTutorLine = "And what is your price?",
            situationId = "interview",
        )

    @Test
    fun `a list item keeps its fields`() {
        val page = ConversationListDto(listOf(dto), nextBefore = "2026-12-24T10:00:00Z").toModel()

        val item = page.items.single()
        assertEquals("Job interview", item.title)
        assertEquals(Instant.parse("2026-12-24T10:00:00Z"), item.startedAt)
        assertEquals(6.5f, item.minutes, 0.001f)
        assertEquals(44, item.learnerShare)
        assertTrue(item.stoppedHalfway)
        assertEquals("2026-12-24T10:00:00Z", page.nextBefore)
    }

    @Test
    fun `a time without a zone is read as UTC and an unreadable one is null`() {
        assertEquals(Instant.parse("2026-12-24T10:00:00Z"), parseServerTime("2026-12-24T10:00:00"))
        assertNull(parseServerTime("yesterday"))
    }

    @Test
    fun `an item with no id is dropped and a blank last line is none`() {
        val page = ConversationListDto(listOf(dto.copy(id = ""), dto.copy(lastTutorLine = " "))).toModel()

        assertEquals(1, page.items.size)
        assertNull(page.items.single().lastTutorLine)
        assertNull(page.nextBefore)
    }

    @Test
    fun `a conversation keeps who said each line`() {
        val detail =
            ConversationDetailDto(
                id = "a1",
                title = "Free talk",
                messages =
                    listOf(
                        ConversationMessageDto("tutor", "Hello!"),
                        ConversationMessageDto("learner", "Hi."),
                        ConversationMessageDto("tutor", " "),
                    ),
            ).toModel()

        assertEquals(listOf(false, true), detail.messages.map { it.fromLearner })
        assertFalse(detail.conversation.stoppedHalfway)
    }
}
