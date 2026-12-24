package io.github.jithinspace.englishtutor.ui.settings

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The "Wording tips" switch in Settings (#265). */
class WordingTipsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val profiles = FakeProfileRepository()

    @Test
    fun `an older server has no switch`() {
        profiles.loadResult = Outcome.Success(Profile(wordingTips = null))

        assertNull(WordingTipsViewModel(profiles).state.value.enabled)
    }

    @Test
    fun `the switch shows what the server has and a change is saved with the rest of the profile`() {
        profiles.loadResult = Outcome.Success(Profile(displayName = "Jithin", wordingTips = true))
        val viewModel = WordingTipsViewModel(profiles)
        assertEquals(true, viewModel.state.value.enabled)

        viewModel.set(false)

        assertEquals(false, viewModel.state.value.enabled)
        assertEquals("Jithin", profiles.saved.single().displayName)
        assertEquals(false, profiles.saved.single().wordingTips)
    }

    @Test
    fun `a change the server did not take goes back and says so`() {
        profiles.loadResult = Outcome.Success(Profile(wordingTips = true))
        profiles.saveError = TutorError.Network
        val viewModel = WordingTipsViewModel(profiles)

        viewModel.set(false)

        assertEquals(true, viewModel.state.value.enabled)
        assertTrue(viewModel.state.value.failed)
    }
}
