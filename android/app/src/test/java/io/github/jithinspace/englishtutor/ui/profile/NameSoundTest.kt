package io.github.jithinspace.englishtutor.ui.profile

import androidx.lifecycle.SavedStateHandle
import io.github.jithinspace.englishtutor.data.profile.NameHeard
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.data.profile.isEnglishSound
import io.github.jithinspace.englishtutor.testing.FakeNameVoice
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import io.github.jithinspace.englishtutor.ui.welcome.WelcomeViewModel
import io.github.jithinspace.englishtutor.ui.welcome.mergeInto
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** "How does it sound?" and "Hear it" (#278). */
class NameSoundTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val voice = FakeNameVoice()

    @Test
    fun `English letters with a few separators are a sound the voice can say`() {
        assertTrue(isEnglishSound("Aanya"))
        assertTrue(isEnglishSound("Ah-nya"))
        assertTrue(isEnglishSound("Jithin K. Thomas"))
        assertFalse(isEnglishSound(""))
        assertFalse(isEnglishSound("Asha7"))
        assertFalse(isEnglishSound("ആശ"))
        assertFalse(isEnglishSound("a".repeat(41)))
    }

    @Test
    fun `an empty field says the name itself, a typed one says what was typed`() {
        assertEquals("Jithin", spokenName(name = " Jithin ", sound = ""))
        assertEquals("Ji-thin", spokenName(name = "Jithin", sound = " Ji-thin "))
        assertTrue(soundIsAcceptable(""))
        assertTrue(soundIsAcceptable("Ji-thin"))
        assertFalse(soundIsAcceptable("Ji7"))
    }

    @Test
    fun `hear says it once at a time and goes back to idle when it was played`() {
        val hearing = NameHearing(voice, CoroutineScope(mainDispatcher.dispatcher))

        hearing.hear("Ji-thin")

        assertEquals(listOf("Ji-thin"), voice.heard)
        assertEquals(HearState.Idle, hearing.state.value)
    }

    @Test
    fun `a problem is shown until the text changes`() {
        voice.result = NameHeard.NotSpeakable
        val hearing = NameHearing(voice, CoroutineScope(mainDispatcher.dispatcher))

        hearing.hear("Jithin")
        assertEquals(HearState.NotSpeakable, hearing.state.value)

        hearing.reset()
        assertEquals(HearState.Idle, hearing.state.value)
    }

    @Test
    fun `nothing is said for blank text`() {
        val hearing = NameHearing(voice, CoroutineScope(mainDispatcher.dispatcher))

        hearing.hear("  ")

        assertTrue(voice.heard.isEmpty())
    }

    @Test
    fun `Profile does not save a spelling the voice cannot say`() {
        val repository = FakeProfileRepository()
        val model = ProfileViewModel(repository, voice)
        model.edit { it.copy(nameSound = "Ji7") }

        model.save()

        assertTrue(repository.saved.isEmpty())

        model.edit { it.copy(nameSound = "Ji-thin") }
        model.save()

        assertEquals("Ji-thin", repository.saved.single().nameSound)
    }

    @Test
    fun `the welcome name step keeps the sound, and a bad sound keeps Continue off`() {
        val model = WelcomeViewModel(FakeProfileRepository(), SavedStateHandle(), voice)
        model.onNameChange("Jithin")
        assertTrue(model.state.value.canContinue)

        model.onNameSoundChange("Ji7")
        assertFalse(model.state.value.canContinue)

        model.onNameSoundChange("Ji-thin")
        assertTrue(model.state.value.canContinue)
        assertEquals("Ji-thin", mergeInto(Profile(), model.state.value).nameSound)
    }
}
