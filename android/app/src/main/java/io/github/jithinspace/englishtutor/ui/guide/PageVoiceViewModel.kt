package io.github.jithinspace.englishtutor.ui.guide

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.audio.PageVoice
import io.github.jithinspace.englishtutor.audio.PageVoiceState
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Hands the one shared [PageVoice] to the pages that have the speaker. */
@HiltViewModel
class PageVoiceViewModel
    @Inject
    constructor(
        private val voice: PageVoice,
    ) : ViewModel() {
        val state: StateFlow<PageVoiceState> = voice.state

        fun pageOpened(
            page: String,
            text: String,
        ) = voice.pageOpened(page, text)

        fun toggle(
            page: String,
            texts: List<String>,
        ) = voice.toggle(page, texts)

        fun linesOpened(
            page: String,
            texts: List<String>,
        ) = voice.linesOpened(page, texts)

        fun sayNow(
            page: String,
            text: String,
        ) = voice.sayNow(page, text)

        fun stop(
            reason: String,
            onlyPage: String? = null,
        ) = voice.stop(reason, onlyPage)
    }
