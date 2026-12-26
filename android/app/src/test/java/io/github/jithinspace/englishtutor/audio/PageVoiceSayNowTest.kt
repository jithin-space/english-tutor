package io.github.jithinspace.englishtutor.audio

import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.guide.PageAudio
import io.github.jithinspace.englishtutor.data.guide.SpokenLine
import io.github.jithinspace.englishtutor.testing.FakeLilySpeaks
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The play button on a Summary correction: a line said on a tap, whatever the sound switch says. */
@OptIn(ExperimentalCoroutinesApi::class)
class PageVoiceSayNowTest {
    private class Lines(
        var fails: Boolean = false,
    ) : PageAudio {
        override suspend fun load(text: String): SpokenLine? =
            if (fails) null else SpokenLine(ReplyAudio(byteArrayOf(1), "mp3", text = text), null)
    }

    private class Holding : Player {
        val played = mutableListOf<String?>()
        var current = CompletableDeferred<Unit>()

        override suspend fun play(
            audio: ReplyAudio,
            onStarted: () -> Unit,
        ) {
            played += audio.text
            current = CompletableDeferred()
            current.await()
        }

        fun finish() = current.complete(Unit)
    }

    private class Polite(
        var silent: Boolean = false,
    ) : Politeness {
        override fun mustStaySilent() = silent
    }

    private val lines = Lines()
    private val player = Holding()
    private val polite = Polite()
    private val speaks = FakeLilySpeaks(initial = false)

    // The sound switch is off in every test unless it says otherwise: the tap must still be heard.
    private val voice = PageVoice(lines, player, speaks, polite, TestScope(UnconfinedTestDispatcher()), now = { 0L })

    @Test
    fun `it plays with the sound switch off`() {
        voice.sayNow("summary:s1", "I went to the market.")

        assertEquals(listOf<String?>("I went to the market."), player.played)
        assertTrue(voice.state.value.speaking)
    }

    @Test
    fun `it is silent when the phone must stay silent`() {
        polite.silent = true

        voice.sayNow("summary:s1", "I went to the market.")

        assertTrue(player.played.isEmpty())
        assertFalse(voice.state.value.speaking)
    }

    @Test
    fun `a second tap stops the first and plays its own sentence`() {
        voice.sayNow("summary:s1", "One.")
        voice.sayNow("summary:s1", "Two.")

        assertEquals(listOf<String?>("One.", "Two."), player.played)
        player.finish()
        assertFalse(voice.state.value.speaking)
    }

    @Test
    fun `leaving the page stops it`() {
        voice.sayNow("summary:s1", "One.")

        voice.stop("page left", onlyPage = "summary:s1")

        assertFalse(voice.state.value.speaking)
    }

    @Test
    fun `a line that cannot be loaded leaves nothing speaking`() {
        lines.fails = true

        voice.sayNow("summary:s1", "One.")

        assertTrue(player.played.isEmpty())
        assertFalse(voice.state.value.speaking)
    }
}
