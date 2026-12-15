package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.ConnectionNotice
import io.github.jithinspace.englishtutor.data.ErrorNote
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.testing.FakeFeedbackRepository
import io.github.jithinspace.englishtutor.testing.FakeFocusRepository
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class HomeViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()
    private val focus = FakeFocusRepository()
    private val feedback = FakeFeedbackRepository()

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
}
