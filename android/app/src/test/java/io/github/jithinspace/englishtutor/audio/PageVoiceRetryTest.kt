package io.github.jithinspace.englishtutor.audio

import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.guide.PageAudio
import io.github.jithinspace.englishtutor.data.guide.SpokenLine
import io.github.jithinspace.englishtutor.testing.FakeLilySpeaks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A line that cannot be loaded never ends the reading (acceptance test E): retry once, then carry on. */
@OptIn(ExperimentalCoroutinesApi::class)
class PageVoiceRetryTest {
    private class Flaky(
        private val failures: MutableMap<String, Int>,
    ) : PageAudio {
        val asked = mutableListOf<String>()

        override suspend fun load(text: String): SpokenLine? {
            asked += text
            val left = failures[text] ?: 0
            if (left > 0) {
                failures[text] = left - 1
                return null
            }
            return SpokenLine(ReplyAudio(byteArrayOf(1), "mp3", text = text), null)
        }
    }

    private class Instant : Player {
        val played = mutableListOf<String>()

        override suspend fun play(
            audio: ReplyAudio,
            onStarted: () -> Unit,
        ) {
            played += audio.text.orEmpty()
        }
    }

    private class Polite : Politeness {
        override fun mustStaySilent() = false
    }

    private fun voice(
        audio: Flaky,
        player: Instant,
    ) = PageVoice(audio, player, FakeLilySpeaks(), Polite(), TestScope(UnconfinedTestDispatcher()), now = { 0L })

    private val lines = listOf("One.", "Two.", "Three.")

    @Test
    fun `a line that fails once is retried and still plays`() {
        val player = Instant()
        voice(Flaky(mutableMapOf("Two." to 1)), player).linesOpened("summary:s", lines)

        assertEquals(lines, player.played)
    }

    @Test
    fun `a line that fails twice is skipped and the third line still plays`() {
        val audio = Flaky(mutableMapOf("Two." to 2))
        val player = Instant()
        voice(audio, player).linesOpened("summary:s", lines)

        assertEquals(listOf("One.", "Three."), player.played)
        assertEquals(listOf("One.", "Two.", "Two.", "Three."), audio.asked)
    }

    @Test
    fun `when every line fails she stays silent and nothing breaks`() {
        val player = Instant()
        val voice = voice(Flaky(lines.associateWith { 2 }.toMutableMap()), player)

        voice.linesOpened("summary:s", lines)

        assertEquals(emptyList<String>(), player.played)
        assertFalse(voice.state.value.speaking)
    }
}
