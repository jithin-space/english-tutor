package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.ScrollState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** The page follows Lily's voice, and a hand scroll only pauses that for 3 seconds. */
class PageFollowTest {
    private var clock = 0L
    private val scroll = ScrollState(0)

    // A 600 px viewport at the top of the window; instant scrolling (reduce motion) so no animation clock is needed.
    private val follow = PageFollow(scroll, { 0f }, { 600 }, { true }, { clock })

    @Test
    fun `a part below the view is scrolled to about a third from the top`() =
        runTest {
            follow.reveal(partTop = 1_000f, partHeight = 100)

            assertEquals(800, scroll.value)
        }

    @Test
    fun `a part that is fully in view does not move the page`() =
        runTest {
            follow.reveal(partTop = 100f, partHeight = 100)

            assertEquals(0, scroll.value)
        }

    @Test
    fun `a part cut off at the bottom is brought into view`() =
        runTest {
            follow.reveal(partTop = 550f, partHeight = 100)

            assertEquals(350, scroll.value)
        }

    @Test
    fun `within 3 seconds of a hand scroll nothing moves, after that the page follows again`() =
        runTest {
            clock = 10_000
            follow.handScrolled()

            clock = 11_000
            follow.reveal(partTop = 1_000f, partHeight = 100)
            assertEquals(0, scroll.value)

            clock = 13_500
            follow.reveal(partTop = 1_000f, partHeight = 100)
            assertEquals(800, scroll.value)
        }
}
