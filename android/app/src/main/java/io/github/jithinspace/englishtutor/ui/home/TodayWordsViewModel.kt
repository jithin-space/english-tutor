package io.github.jithinspace.englishtutor.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TodayWords
import io.github.jithinspace.englishtutor.data.words.WordsSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Today's three words for the Home card (#199). Null: show nothing (the server has none for today). */
@HiltViewModel
class TodayWordsViewModel
    @Inject
    constructor(
        private val source: WordsSource,
    ) : ViewModel() {
        private val _words = MutableStateFlow<TodayWords?>(null)
        val words: StateFlow<TodayWords?> = _words.asStateFlow()

        /** Called when Home comes back into view; a failed reload keeps the shown card, an empty answer removes it. */
        fun refresh() {
            viewModelScope.launch {
                // Only the server saying "none" takes the card away; a failure keeps what is shown.
                val answer = source.today()
                if (answer is Outcome.Success) _words.value = answer.value
            }
        }
    }
