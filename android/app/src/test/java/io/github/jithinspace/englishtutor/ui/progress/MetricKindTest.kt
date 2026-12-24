package io.github.jithinspace.englishtutor.ui.progress

import io.github.jithinspace.englishtutor.data.Metric
import io.github.jithinspace.englishtutor.data.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The Progress measures and how a change is put into words (#194). */
class MetricKindTest {
    @Test
    fun `a change is whole, signed, and small ones are the same`() {
        assertNull(signedChange(null))
        assertEquals(0, signedChange(0.3))
        assertEquals(0, signedChange(-0.4))
        assertEquals(6, signedChange(5.6))
        assertEquals(-2, signedChange(-2.2))
    }

    @Test
    fun `each kind reads its own measure`() {
        val progress =
            Progress(
                startingPoint = null,
                talkingShare = Metric(value = 1.0),
                wordsPerAnswer = Metric(value = 2.0),
                differentWords = Metric(value = 3.0),
                practiceMinutes = Metric(value = 4.0),
                fillers =
                    io.github.jithinspace.englishtutor.data
                        .FillersTrend(),
                unlocks = emptyList(),
                mistakes = emptyList(),
            )

        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), MetricKind.entries.map { it.of(progress).value })
    }
}
