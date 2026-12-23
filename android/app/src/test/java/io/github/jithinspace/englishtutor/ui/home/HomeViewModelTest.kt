package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.ConnectionNotice
import io.github.jithinspace.englishtutor.data.ErrorNote
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.testing.FakeFeedbackRepository
import io.github.jithinspace.englishtutor.testing.FakeFocusRepository
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class HomeViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()
    private val focus = FakeFocusRepository()
    private val feedback = FakeFeedbackRepository()
    private val profile = FakeProfileRepository()
    private val sessionLength = FakeSessionLength()

    private val stats =
        PracticeStats(
            currentStreakDays = 2,
            practisedToday = true,
            practiceDaysLast7 = 2,
            last7Days = listOf(PracticeDay(LocalDate.of(2026, 12, 12), 1)),
        )

    private val notice = ConnectionNotice()

    private fun viewModel(configured: Boolean = true) =
        HomeViewModel(
            repository,
            focus,
            if (configured) FakeSettingsRepository("https://tutor.example.org/", "token") else FakeSettingsRepository(),
            notice,
            feedback,
            profile,
            sessionLength,
        )

    @Test
    fun `shows the streak once the server answers`() {
        repository.statsResult = Outcome.Success(stats)
        val model = viewModel()

        model.refresh()

        assertEquals(stats, model.state.value.stats)
    }

    @Test
    fun `updates the streak when the screen comes back into view`() {
        repository.statsResult = Outcome.Success(stats)
        val model = viewModel()
        model.refresh()

        repository.statsResult = Outcome.Success(stats.copy(currentStreakDays = 3))
        model.refresh()

        val streak = model.state.value.stats
        assertEquals(3, streak?.currentStreakDays)
    }

    @Test
    fun `keeps the screen usable without a streak when stats fail`() {
        val model = viewModel()
        model.refresh()
        val state = model.state.value

        assertNull(state.stats)
        assertEquals(emptyList<Any>(), state.focusAreas)
    }

    @Test
    fun `knows when the server is not set up`() {
        assertFalse(viewModel(configured = false).state.value.isConfigured)
    }

    @Test
    fun `lists the focus areas of the last session and opens one row at a time`() =
        runTest {
            val model = viewModel()
            focus.replaceWith(
                SessionSummary(
                    "ok",
                    emptyList(),
                    listOf(
                        ErrorNote("articles", "go to office", "the office"),
                        ErrorNote("past tense", "I goed", "went"),
                    ),
                    emptyList(),
                ),
            )

            val areas = model.state.value.focusAreas
            val titles = areas.map { it.title }
            assertEquals(listOf("articles", "past tense"), titles)

            model.toggleArea(0)
            model.toggleArea(1)
            assertEquals(1, model.state.value.openArea)
            model.toggleArea(1)
            assertNull(model.state.value.openArea)

            model.toggleArea(0)
            model.closeArea()
            assertNull(model.state.value.openArea)
        }

    @Test
    fun `shows the connected host once and clears it when dismissed`() {
        val model = viewModel()

        notice.post("tutor.example.org")
        assertEquals("tutor.example.org", model.state.value.connectedHost)

        model.dismissNotice()
        assertNull(model.state.value.connectedHost)
    }

    @Test
    fun `a learner with no finished session is new, one with sessions is not`() {
        repository.statsResult = Outcome.Success(stats.copy(totalSessions = 0))
        val model = viewModel()
        model.refresh()
        assertTrue(model.state.value.isNewLearner)

        repository.statsResult = Outcome.Success(stats.copy(totalSessions = 4))
        model.refresh()
        assertFalse(model.state.value.isNewLearner)
    }

    @Test
    fun `offers the session lengths and the name from the profile`() {
        profile.loadResult = Outcome.Success(Profile(displayName = "Asha", sessionMinutes = listOf(5, 10, 20)))

        val model = viewModel()
        model.refresh()

        assertEquals(listOf(5, 10, 20), model.state.value.lengths)
        assertEquals("Asha", model.state.value.name)
    }

    @Test
    fun `offers 5, 10 and 15 minutes when an older server lists none`() {
        val model = viewModel()
        model.refresh()

        assertEquals(listOf(5, 10, 15), model.state.value.lengths)
    }

    @Test
    fun `keeps the chosen length and today's topic`() {
        val model = viewModel()

        model.selectMinutes(15)
        model.setTopic("Meetings at work")

        assertEquals(15, sessionLength.minutes)
        assertEquals("Meetings at work", model.state.value.topic)

        model.setTopic(null)
        assertNull(model.state.value.topic)
    }

    @Test
    fun `a stored length the server does not offer is replaced by the nearest one`() {
        profile.loadResult = Outcome.Success(Profile(sessionMinutes = listOf(5, 10, 15)))
        sessionLength.minutes = 20

        viewModel().refresh()

        assertEquals(15, sessionLength.minutes)
    }

    @Test
    fun `the nearest offered length, the shorter one on a tie`() {
        assertEquals(10, nearestLength(listOf(5, 10, 15), 10))
        assertEquals(5, nearestLength(listOf(5, 15), 10))
        assertEquals(15, nearestLength(listOf(5, 10, 15), 40))
        assertEquals(7, nearestLength(emptyList(), 7))
    }
}
