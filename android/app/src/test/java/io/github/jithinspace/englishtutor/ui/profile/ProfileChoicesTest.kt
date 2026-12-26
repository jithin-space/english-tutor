package io.github.jithinspace.englishtutor.ui.profile

import io.github.jithinspace.englishtutor.ui.welcome.Goal
import io.github.jithinspace.englishtutor.ui.welcome.WorkField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileChoicesTest {
    private fun goals(text: String) = readMany(text, GOAL_OPTIONS) { it.topic }

    @Test
    fun `saved goals that match the welcome names are ticked and nothing else is invented`() {
        val read = goals("Job interviews, Daily life")

        assertEquals(listOf(Goal.Interviews, Goal.Daily), read.chosen)
        assertTrue(!read.otherOpen)
        assertEquals("Job interviews, Daily life", writeMany(read, GOAL_OPTIONS) { it.topic })
    }

    @Test
    fun `words that match no row fill Other, so an old typed goal is never dropped`() {
        val read = goals("job interviews, learn Konkani, make friends")

        assertEquals(listOf(Goal.Interviews), read.chosen)
        assertTrue(read.otherOpen)
        assertEquals("learn Konkani, make friends", read.other)
        assertEquals(
            "Job interviews, learn Konkani, make friends",
            writeMany(read, GOAL_OPTIONS) { it.topic },
        )
    }

    @Test
    fun `an Other row left empty adds no words`() {
        val answer = Many(listOf(Goal.Confidence), other = "  ", otherOpen = true)

        assertEquals("Confidence", writeMany(answer, GOAL_OPTIONS) { it.topic })
    }

    @Test
    fun `work matches a field or becomes Something else with the old words filled in`() {
        assertEquals(WorkField.Education, readOne("education", WORK_OPTIONS) { it.value }.chosen)

        val old = readOne("Teacher trainer", WORK_OPTIONS) { it.value }
        assertNull(old.chosen)
        assertTrue(old.otherOpen)
        assertEquals("Teacher trainer", old.other)
        assertEquals("Teacher trainer", writeOne(old) { it.value })
        assertEquals("", writeOne(readOne("  ", WORK_OPTIONS) { it.value }) { it.value })
    }

    @Test
    fun `first language and interests read the same way`() {
        assertEquals(FirstLanguage.Tamil, readOne("Tamil", LANGUAGE_OPTIONS) { it.value }.chosen)
        assertEquals("Konkani", readOne("Konkani", LANGUAGE_OPTIONS) { it.value }.other)

        val interests = readMany("Cooking, Travel, Chess", INTEREST_OPTIONS) { it.value }
        assertEquals(listOf(Interest.Cooking, Interest.Travel), interests.chosen)
        assertEquals("Chess", interests.other)
        assertEquals("Cooking, Travel, Chess", writeMany(interests, INTEREST_OPTIONS) { it.value })
    }
}
