package io.github.jithinspace.englishtutor.ui.topic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.topic.RecentTopics
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The topics the learner chose lately, kept on the phone, for the "What shall we talk about?" sheet (#101). */
@HiltViewModel
class TopicViewModel
    @Inject
    constructor(
        private val recents: RecentTopics,
    ) : ViewModel() {
        val recent: StateFlow<List<String>> =
            recents.topics.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        fun remember(topic: String) {
            viewModelScope.launch { recents.add(topic) }
        }

        fun forget(topic: String) {
            viewModelScope.launch { recents.remove(topic) }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
