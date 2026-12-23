package io.github.jithinspace.englishtutor.ui.plan

import io.github.jithinspace.englishtutor.data.LearnerPlan
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.PlanStep
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlanViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()

    @Test
    fun `shows the plan as read only text`() {
        val plan = LearnerPlan("Articles", listOf(PlanStep("s1", "Articles", "Often wrong")), "I moved Articles up.")
        repository.planResult = Outcome.Success(plan)

        val state = PlanViewModel(repository).state.value

        assertFalse(state.loading)
        assertEquals(plan, state.plan)
        assertFalse(state.isEmpty)
    }

    @Test
    fun `a new learner has an empty plan`() {
        repository.planResult = Outcome.Success(LearnerPlan(null, emptyList(), null))

        assertTrue(PlanViewModel(repository).state.value.isEmpty)
    }

    @Test
    fun `a failure can be tried again`() {
        repository.planResult = Outcome.Failure(TutorError.Network)
        val model = PlanViewModel(repository)
        assertTrue(model.state.value.failed)
        assertNull(model.state.value.plan)

        repository.planResult = Outcome.Success(LearnerPlan("Articles", emptyList(), null))
        model.load()

        assertFalse(model.state.value.failed)
        assertEquals(
            "Articles",
            model.state.value.plan
                ?.focusSkill,
        )
    }
}
