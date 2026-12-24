package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

/** What the "Preparing your summary" page says (conversation spec, "Ending"). */
class PreparingStageTest {
    @Test
    fun `waiting is the plain page with a spinner`() {
        assertEquals(PreparingStage.Waiting, preparingStage(ConversationUiState()))
    }

    @Test
    fun `after 20 seconds it says it takes longer`() {
        assertEquals(PreparingStage.Slow, preparingStage(ConversationUiState(summarySlow = true)))
    }

    @Test
    fun `a failure offers Try again`() {
        assertEquals(PreparingStage.Failed, preparingStage(ConversationUiState(summaryFailed = true)))
    }

    @Test
    fun `a failure wins over the slow note`() {
        assertEquals(
            PreparingStage.Failed,
            preparingStage(ConversationUiState(summarySlow = true, summaryFailed = true)),
        )
    }
}
