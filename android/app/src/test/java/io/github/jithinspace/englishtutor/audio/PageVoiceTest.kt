package io.github.jithinspace.englishtutor.audio

import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.guide.PageAudio
import io.github.jithinspace.englishtutor.data.guide.SpokenLine
import io.github.jithinspace.englishtutor.testing.FakeLilySpeaks
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lily's voice outside a session (#300): on by default, once per visit, polite, one switch. */
@OptIn(ExperimentalCoroutinesApi::class)
class PageVoiceTest {
    private class FakePageAudio : PageAudio {
        val asked = mutableListOf<String>()
        var available = true

        override suspend fun load(text: String): SpokenLine? {
            asked += text
            return if (available) SpokenLine(ReplyAudio(byteArrayOf(1), "mp3", text = text), null) else null
        }
    }

    private class HoldingPlayer : Player {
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

    private class FakePoliteness(
        var silent: Boolean = false,
    ) : Politeness {
        override fun mustStaySilent() = silent
    }

    private val audio = FakePageAudio()
    private val player = HoldingPlayer()
    private val speaks = FakeLilySpeaks()
    private val politeness = FakePoliteness()
    private var clock = 0L
    private val stops = mutableListOf<String>()
    private val voice =
        PageVoice(
            audio,
            player,
            speaks,
            politeness,
            TestScope(UnconfinedTestDispatcher()),
            now = { clock },
            onStop = { stops += it },
        )

    @Test
    fun `a page is read when it opens, because her voice is on by default`() {
        voice.pageOpened("home", "Hi, today let us talk about travel.")

        assertEquals(listOf("Hi, today let us talk about travel."), audio.asked)
        assertTrue(voice.state.value.speaking)
    }

    @Test
    fun `the same words are not read again on the next visit, but after four hours or new words they are`() {
        voice.pageOpened("home", "Line one.")
        player.finish()
        clock += 60_000
        voice.pageOpened("home", "Line one.")
        assertEquals(1, player.plays)

        voice.pageOpened("home", "A new suggestion.")
        player.finish()
        assertEquals(2, player.plays)

        clock += PageVoice.AGAIN_AFTER_MILLIS
        voice.pageOpened("home", "A new suggestion.")
        assertEquals(3, player.plays)
    }

    @Test
    fun `nothing is read when she is muted or the phone must stay silent`() {
        politeness.silent = true
        voice.pageOpened("home", "Line one.")
        assertEquals(0, player.plays)

        politeness.silent = false
        voice.toggle("home", listOf("Line one.")) // a tap on the button switches the setting off
        voice.pageOpened("progress", "Line two.")
        assertFalse(voice.state.value.enabled)
        assertEquals(0, player.plays)
    }

    @Test
    fun `the button always switches the setting, even while she speaks, and leaving a page stops her`() {
        voice.pageOpened("home", "Line one.")
        voice.toggle("home", listOf("Line one."))
        assertFalse(voice.state.value.speaking)
        assertFalse(voice.state.value.enabled)
        assertFalse(runBlocking { speaks.isEnabled() })
        voice.toggle("home", listOf("Line one."))
        assertTrue(voice.state.value.enabled)
        assertTrue(voice.state.value.speaking)
        voice.stop("touch")
        assertTrue(voice.state.value.enabled)

        voice.pageOpened("progress", "Line two.")
        assertTrue(voice.state.value.speaking)
        voice.stop("test")
        assertFalse(voice.state.value.speaking)
    }

    @Test
    fun `turning sound on on a silent phone still says on and plays nothing`() {
        voice.toggle("home", listOf("Line one.")) // off
        politeness.silent = true

        voice.toggle("home", listOf("Line one.")) // on again

        assertTrue(voice.state.value.enabled)
        assertTrue(runBlocking { speaks.isEnabled() })
        assertEquals(0, player.plays)
    }

    @Test
    fun `a page that is left does not cut off the page that opened after it`() {
        voice.pageOpened("progress", "Line two.")

        voice.stop("page left", onlyPage = "home") // home goes away late, progress is already reading
        assertTrue(voice.state.value.speaking)

        voice.stop("page left", onlyPage = "progress")
        assertFalse(voice.state.value.speaking)
    }

    @Test
    fun `switching sound off in Settings stops her at once`() {
        voice.pageOpened("home", "Line one.")
        assertTrue(voice.state.value.speaking)

        runBlocking { speaks.setEnabled(false) }

        assertFalse(voice.state.value.speaking)
        assertFalse(voice.state.value.enabled)
    }

    @Test
    fun `two quick taps end on the setting the last tap asked for`() {
        voice.toggle("home", listOf("Line one."))
        voice.toggle("home", listOf("Line one."))

        assertTrue(voice.state.value.enabled)
        assertTrue(runBlocking { speaks.isEnabled() })
    }

    @Test
    fun `a stop is logged with its reason, only while she speaks`() {
        voice.stop("early")
        voice.pageOpened("home", "Line one.")
        voice.stop("touch")

        assertEquals(listOf("touch"), stops)
    }

    @Test
    fun `no audio means silence and the page still works`() {
        audio.available = false

        voice.pageOpened("home", "Line one.")

        assertEquals(0, player.plays)
        assertFalse(voice.state.value.speaking)
    }
}
