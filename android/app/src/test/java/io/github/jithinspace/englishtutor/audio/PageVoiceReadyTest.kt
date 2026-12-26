package io.github.jithinspace.englishtutor.audio

import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.guide.PageAudio
import io.github.jithinspace.englishtutor.data.guide.SpokenLine
import io.github.jithinspace.englishtutor.testing.FakeLilySpeaks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Summary page waits for her first line (at most a few seconds) and then reads without a gap. */
@OptIn(ExperimentalCoroutinesApi::class)
class PageVoiceReadyTest {
    private class Slow(
        private val millis: Long,
    ) : PageAudio {
        val asked = mutableListOf<String>()

        override suspend fun load(text: String): SpokenLine? {
            asked += text
            delay(millis)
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

    private val lines = listOf("One.", "Two.")

    private fun voice(
        scope: CoroutineScope,
        audio: PageAudio,
        speaks: FakeLilySpeaks = FakeLilySpeaks(),
        player: Player = Instant(),
    ) = PageVoice(audio, player, speaks, Polite(), scope, now = { 0L })

    @Test
    fun `the page waits until the first line is loaded, and every line is asked for at once`() =
        runTest {
            val audio = Slow(millis = 1_500)
            val voice = voice(backgroundScope, audio)

            voice.makeReady(lines, timeoutMillis = 4_000)

            assertEquals(1_500L, currentTime)
            assertEquals(lines, audio.asked)
        }

    @Test
    fun `a voice that is too slow is not waited for beyond the limit`() =
        runTest {
            val audio = Slow(millis = 10_000)
            val voice = voice(backgroundScope, audio)

            voice.makeReady(lines, timeoutMillis = 4_000)

            assertEquals(4_000L, currentTime)
        }

    @Test
    fun `with the sound off the page is not held back at all`() =
        runTest {
            val speaks = FakeLilySpeaks()
            speaks.setEnabled(false)
            val audio = Slow(millis = 1_500)
            val voice = voice(backgroundScope, audio, speaks)
            // Let the voice hear the setting before the page asks.
            runCurrent()

            voice.makeReady(lines, timeoutMillis = 4_000)

            assertEquals(0L, currentTime)
            assertTrue(audio.asked.isEmpty())
        }

    @Test
    fun `once ready, reading does not ask for the lines again`() {
        val scope = TestScope(UnconfinedTestDispatcher())
        val audio = Slow(millis = 0)
        val player = Instant()
        val voice = voice(scope, audio, player = player)

        kotlinx.coroutines.runBlocking { voice.makeReady(lines, timeoutMillis = 4_000) }
        voice.linesOpened("summary:s", lines)

        assertEquals(lines, player.played)
        assertEquals(lines, audio.asked)
    }
}
