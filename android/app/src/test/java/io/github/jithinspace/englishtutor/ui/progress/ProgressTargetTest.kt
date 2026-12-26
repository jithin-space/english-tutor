package io.github.jithinspace.englishtutor.ui.progress

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The daily goal from the profile reaches the Progress bars; no goal, or no profile, means no line. */
class ProgressTargetTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()
    private val profile = FakeProfileRepository()

    private fun refreshed(): ProgressUiState {
        repository.statsResult = Outcome.Success(PracticeStats(0, false, 0, emptyList()))
        val model = ProgressViewModel(repository, profile)
        model.refresh()
        return model.state.value
    }

    @Test
    fun `a chosen goal is the target of the line`() {
        profile.loadResult = Outcome.Success(Profile(dailyTargetMinutes = 10))

        assertEquals(10, refreshed().targetMinutes)
    }

    @Test
    fun `an older goal is shown as the nearest offered length`() {
        profile.loadResult = Outcome.Success(Profile(dailyTargetMinutes = 30))

        assertEquals(15, refreshed().targetMinutes)
    }

    @Test
    fun `no goal, or a profile that cannot be read, means no line`() {
        profile.loadResult = Outcome.Success(Profile(dailyTargetMinutes = null))
        assertNull(refreshed().targetMinutes)

        profile.loadResult = Outcome.Failure(TutorError.Network)
        assertNull(refreshed().targetMinutes)
    }
}
