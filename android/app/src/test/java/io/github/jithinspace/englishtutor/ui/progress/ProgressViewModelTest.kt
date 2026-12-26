package io.github.jithinspace.englishtutor.ui.progress

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProgressViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()
    private val empty = PracticeStats(0, false, 0, emptyList())

    @Test
    fun `fewer fillers than last week is better, a small change is steady`() {
        assertEquals(Trend.Better, trendOf(lastWeek = 6.0, thisWeek = 4.0))
        assertEquals(Trend.Worse, trendOf(lastWeek = 4.0, thisWeek = 6.0))
        assertEquals(Trend.Steady, trendOf(lastWeek = 4.0, thisWeek = 4.3))
    }

    @Test
    fun `no trend when a week has no speech`() {
        assertEquals(Trend.Unknown, trendOf(lastWeek = null, thisWeek = 4.0))
        assertEquals(Trend.Unknown, trendOf(lastWeek = 4.0, thisWeek = null))
    }

    @Test
    fun `shows the first-day state until a session has been practised`() {
        repository.statsResult = Outcome.Success(empty)
        val model = ProgressViewModel(repository, FakeProfileRepository())
        assertFalse(model.state.value.isFirstDay)

        model.refresh()

        assertTrue(model.state.value.isFirstDay)
        repository.statsResult = Outcome.Success(empty.copy(totalSessions = 3))
        model.refresh()
        assertFalse(model.state.value.isFirstDay)
    }

    @Test
    fun `a failed load is loaded but has no stats`() {
        val model = ProgressViewModel(repository, FakeProfileRepository())

        model.refresh()

        assertTrue(model.state.value.loaded)
        assertNull(model.state.value.stats)
        assertFalse(model.state.value.isFirstDay)
    }

    @Test
    fun `retry after a failed load shows the stats and clears loading`() {
        val model = ProgressViewModel(repository, FakeProfileRepository())
        model.refresh()
        assertNull(model.state.value.stats)
        assertFalse(model.state.value.loading)

        repository.statsResult = Outcome.Success(empty.copy(totalSessions = 2))
        model.refresh()

        val shown = model.state.value
        assertEquals(2, shown.stats?.totalSessions)
        assertFalse(model.state.value.loading)
    }
}
