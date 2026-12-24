package io.github.jithinspace.englishtutor.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.TodayWords
import io.github.jithinspace.englishtutor.data.words.WordsSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Today's three words for the Home card (#199). Null: show nothing (no words, an old server, no network). */
@HiltViewModel
class TodayWordsViewModel
    @Inject
    constructor(
        private val source: WordsSource,
    ) : ViewModel() {
        private val _words = MutableStateFlow<TodayWords?>(null)
        val words: StateFlow<TodayWords?> = _words.asStateFlow()

        /** Called whenever Home comes back into view; a failed reload keeps the card that is shown. */
        fun refresh() {
            viewModelScope.launch {
                val loaded = source.today()
                if (loaded != null || _words.value == null) _words.value = loaded
            }
        }
    }
