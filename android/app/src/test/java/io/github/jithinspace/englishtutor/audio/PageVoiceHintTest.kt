package io.github.jithinspace.englishtutor.audio

import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.guide.PageAudio
import io.github.jithinspace.englishtutor.data.guide.SpokenLine
import io.github.jithinspace.englishtutor.testing.FakeLilySpeaks
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The "Tap to mute" bubble (#300): once, the first time she speaks, for five seconds. */
@OptIn(ExperimentalCoroutinesApi::class)
class PageVoiceHintTest {
    private class Audio : PageAudio {
        override suspend fun load(text: String): SpokenLine =
            SpokenLine(ReplyAudio(byteArrayOf(1), "mp3", text = text), null)
    }

    private class Holding : Player {
        override suspend fun play(
            audio: ReplyAudio,
            onStarted: () -> Unit,
        ) = CompletableDeferred<Unit>().await()
    }

    private class Polite : Politeness {
        override fun mustStaySilent() = false
    }

    private val speaks = FakeLilySpeaks()
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val voice = PageVoice(Audio(), Holding(), speaks, Polite(), scope, now = { 0L })

    @Test
    fun `the first time she speaks the bubble shows, then fades after five seconds`() {
        voice.pageOpened("home", "Hi.")

        assertTrue(voice.state.value.showMuteHint)
        assertTrue(speaks.hintShown)
        scope.advanceTimeBy(PageVoice.HINT_MILLIS + 1)
        assertFalse(voice.state.value.showMuteHint)
    }

    @Test
    fun `it is not shown again once it has been shown`() {
        speaks.hintShown = true

        voice.pageOpened("home", "Hi.")

        assertFalse(voice.state.value.showMuteHint)
    }

    @Test
    fun `a tap on the speaker takes the bubble away`() {
        voice.pageOpened("home", "Hi.")

        voice.toggle("home", "Hi.")

        assertFalse(voice.state.value.showMuteHint)
    }
}
