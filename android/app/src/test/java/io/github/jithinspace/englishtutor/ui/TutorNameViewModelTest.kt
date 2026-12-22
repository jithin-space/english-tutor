package io.github.jithinspace.englishtutor.ui

import io.github.jithinspace.englishtutor.data.TutorNameHolder
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class TutorNameViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val holder = TutorNameHolder()
    private val profiles = FakeProfileRepository()

    @Test
    fun `loads the profile when connected and forgets the name when signed out`() =
        runTest {
            val settings = FakeSettingsRepository(url = "https://x.test", token = "token-1")
            TutorNameViewModel(holder, profiles, settings)
            assertEquals(1, profiles.loads)

            holder.set("Asha")
            settings.clearToken()

            assertNull(holder.name.value)
        }

    @Test
    fun `reloads when someone connects after launch`() =
        runTest {
            val settings = FakeSettingsRepository()
            TutorNameViewModel(holder, profiles, settings)
            assertEquals(0, profiles.loads)

            settings.save("https://x.test", "token-2", null)

            assertEquals(1, profiles.loads)
        }
}
