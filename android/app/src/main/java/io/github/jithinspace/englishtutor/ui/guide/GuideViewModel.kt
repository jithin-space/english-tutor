package io.github.jithinspace.englishtutor.ui.guide

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.audio.GuideState
import io.github.jithinspace.englishtutor.audio.GuideVoice
import io.github.jithinspace.englishtutor.data.guide.GuideClip
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Hands the one shared [GuideVoice] to the onboarding screens, so the pill keeps its state from page to page. */
@HiltViewModel
class GuideViewModel
    @Inject
    constructor(
        private val voice: GuideVoice,
    ) : ViewModel() {
        val state: StateFlow<GuideState> = voice.state

        fun pageOpened(
            clip: GuideClip,
            autoRead: Boolean,
        ) = voice.pageOpened(clip, autoRead)

        fun toggle(clip: GuideClip) = voice.toggle(clip)

        fun stop() = voice.stop()

        fun finish() = voice.finish()
    }
