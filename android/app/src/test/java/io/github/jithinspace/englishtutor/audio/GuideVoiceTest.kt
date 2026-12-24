package io.github.jithinspace.englishtutor.audio

import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.guide.GuideAudio
import io.github.jithinspace.englishtutor.data.guide.GuideClip
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The onboarding speaker pill's rules (join-flow spec 11): off until tapped, reads each page, stops on leaving. */
@OptIn(ExperimentalCoroutinesApi::class)
class GuideVoiceTest {
    private class FakeGuideAudio : GuideAudio {
        val asked = mutableListOf<String>()
        var available = true

        override suspend fun load(clip: GuideClip): ReplyAudio? {
            asked += clip.key
            return if (available) ReplyAudio(byteArrayOf(1), "mp3") else null
        }
    }

    /** Speaks until [finish] is called, so a test can look at the "speaking" state. */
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

    private val audio = FakeGuideAudio()
    private val player = HoldingPlayer()
    private val voice = GuideVoice(audio, player, TestScope(UnconfinedTestDispatcher()))
    private val page = GuideClip("why")

    @Test
    fun `a page is not read while the pill is off`() {
        voice.pageOpened(page)

        assertEquals(emptyList<String>(), audio.asked)
        assertFalse(voice.state.value.on)
    }

    @Test
    fun `tapping the pill turns it on and reads this page`() {
        voice.toggle(page)

        assertTrue(voice.state.value.on)
        assertTrue(voice.state.value.speaking)
        assertEquals(listOf("why"), audio.asked)
    }

    @Test
    fun `when the page has been read the pill stays on and the next page is read on its own`() {
        voice.toggle(page)
        player.finish()
        assertFalse(voice.state.value.speaking)

        voice.pageOpened(GuideClip("work"))

        assertTrue(voice.state.value.on)
        assertEquals(listOf("why", "work"), audio.asked)
    }

    @Test
    fun `tapping while it speaks stops it, stays on and does not read the page again`() {
        voice.toggle(page)

        voice.toggle(page)

        assertFalse(voice.state.value.speaking)
        assertTrue(voice.state.value.on)
        assertEquals(1, player.plays)
    }

    @Test
    fun `tapping when on and quiet turns it off`() {
        voice.toggle(page)
        voice.stop()

        voice.toggle(page)

        assertFalse(voice.state.value.on)
    }

    @Test
    fun `leaving a page stops the voice but keeps the pill on`() {
        voice.toggle(page)

        voice.stop()

        assertFalse(voice.state.value.speaking)
        assertTrue(voice.state.value.on)
    }

    @Test
    fun `a page that opens with TalkBack on is not read by itself`() {
        voice.toggle(page)
        voice.stop()

        voice.pageOpened(GuideClip("level"), autoRead = false)

        assertEquals(listOf("why"), audio.asked)
    }

    @Test
    fun `no audio puts the pill back to off and nothing speaks`() {
        audio.available = false

        voice.toggle(page)

        assertFalse(voice.state.value.on)
        assertFalse(voice.state.value.speaking)
        assertEquals(0, player.plays)
    }

    @Test
    fun `when onboarding ends the voice stops and the pill is off again`() {
        voice.toggle(page)

        voice.finish()

        assertEquals(GuideState(), voice.state.value)
    }
}
