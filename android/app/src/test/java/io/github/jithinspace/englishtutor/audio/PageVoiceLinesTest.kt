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
import org.junit.Assert.assertNull
import org.junit.Test

/** The Summary's two lines (#299): read in order, one after the other, with the number of the one playing. */
@OptIn(ExperimentalCoroutinesApi::class)
class PageVoiceLinesTest {
    private class Lines : PageAudio {
        val asked = mutableListOf<String>()

        override suspend fun load(text: String): SpokenLine? {
            asked += text
            return SpokenLine(ReplyAudio(byteArrayOf(1), "mp3", text = text), null)
        }
    }

    private class Holding : Player {
        var current = CompletableDeferred<Unit>()
        var plays = 0

        override suspend fun play(
            audio: ReplyAudio,
            onStarted: () -> Unit,
        ) {
            plays++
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

    private val audio = Lines()
    private val player = Holding()
    private val polite = Polite()
    private val voice =
        PageVoice(audio, player, FakeLilySpeaks(), polite, TestScope(UnconfinedTestDispatcher()), now = { 0L })

    @Test
    fun `the lines are read one after the other and the index says which is playing`() {
        voice.linesOpened("summary:s1", listOf("That went well.", "Next, articles."))

        assertEquals(0, voice.state.value.index)
        player.finish()
        assertEquals(1, voice.state.value.index)
        assertEquals(listOf("That went well.", "Next, articles."), audio.asked)
        player.finish()
        assertFalse(voice.state.value.speaking)
        assertNull(voice.state.value.index)
    }

    @Test
    fun `stopping ends the second line before it starts`() {
        voice.linesOpened("summary:s1", listOf("One.", "Two."))

        voice.stop()
        player.finish()

        assertEquals(1, player.plays)
        assertNull(voice.state.value.index)
    }

    @Test
    fun `a phone that must stay silent hears nothing, and the same lines are not read twice in a row`() {
        polite.silent = true
        voice.linesOpened("summary:s1", listOf("One."))
        assertEquals(0, player.plays)

        polite.silent = false
        voice.linesOpened("summary:s1", listOf("One."))
        player.finish()
        voice.linesOpened("summary:s1", listOf("One."))

        assertEquals(1, player.plays)
    }
}
