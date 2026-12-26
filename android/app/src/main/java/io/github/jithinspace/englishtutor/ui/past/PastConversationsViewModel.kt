package io.github.jithinspace.englishtutor.ui.past

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The two things that can go wrong on this page, each with its own words. */
enum class PastProblem { LoadFailed, DeleteFailed }

data class PastUiState(
    val items: List<Conversation> = emptyList(),
    /** Passed back as `before` to get the next 20; null at the end of the list. */
    val nextBefore: String? = null,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    /** The next page could not be loaded: the list ends with "Try again" until the learner taps it. */
    val moreFailed: Boolean = false,
    val problem: PastProblem? = null,
    /** A delete is waiting for the server. */
    val deleting: Boolean = false,
    /** A talk was just deleted: the page says "Talk deleted" (no undo). */
    val deleted: Boolean = false,
) {
    val isEmpty: Boolean get() = !loading && problem == null && items.isEmpty() && !deleted
}

/** Past conversations (#304): the list, paged by date, and delete after the learner confirmed it. */
@HiltViewModel
class PastConversationsViewModel
    @Inject
    constructor(
        private val repository: TutorRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(PastUiState())
        val state: StateFlow<PastUiState> = _state.asStateFlow()

        private var loadJob: Job? = null

        init {
            load()
        }

        fun load() {
            loadJob?.cancel()
            _state.update { it.copy(loading = true, problem = null) }
            loadJob =
                viewModelScope.launch {
                    when (val result = repository.conversations()) {
                        is Outcome.Success ->
                            _state.update {
                                it.copy(
                                    items = result.value.items,
                                    nextBefore = result.value.nextBefore,
                                    loading = false,
                                )
                            }
                        is Outcome.Failure ->
                            _state.update { it.copy(loading = false, problem = PastProblem.LoadFailed) }
                    }
                }
        }

        /** The end of the list came into view: ask for the next 20. */
        fun loadMore() {
            val before = _state.value.nextBefore ?: return
            if (_state.value.loading || _state.value.loadingMore) return
            _state.update { it.copy(loadingMore = true, moreFailed = false) }
            viewModelScope.launch {
                when (val result = repository.conversations(before)) {
                    is Outcome.Success ->
                        _state.update {
                            val known = it.items.map { c -> c.id }.toSet()
                            it.copy(
                                items = it.items + result.value.items.filter { c -> c.id !in known },
                                nextBefore = result.value.nextBefore,
                                loadingMore = false,
                            )
                        }
                    // The rows already shown stay; "Try again" at the end asks for the page again.
                    is Outcome.Failure -> _state.update { it.copy(loadingMore = false, moreFailed = true) }
                }
            }
        }

        /**
         * Deletes one talk after the learner confirmed. The row goes away once the server has said yes; a refusal
         * (a talk still running) or a lost connection leaves the row and says so. A second call for a talk that is
         * already gone is the same as the first: the list is asked again and the row is not there.
         */
        fun delete(conversation: Conversation) {
            if (_state.value.deleting) return
            _state.update { it.copy(deleting = true, problem = null, deleted = false) }
            viewModelScope.launch {
                when (repository.deleteConversation(conversation.id)) {
                    is Outcome.Success -> removed(conversation)
                    is Outcome.Failure -> confirmGone(conversation)
                }
            }
        }

        private suspend fun confirmGone(conversation: Conversation) {
            val page = repository.conversations()
            val stillThere = page is Outcome.Success && page.value.items.any { it.id == conversation.id }
            val unknown = page is Outcome.Failure
            if (stillThere || unknown) {
                _state.update { it.copy(deleting = false, problem = PastProblem.DeleteFailed) }
            } else {
                removed(conversation)
            }
        }

        private fun removed(conversation: Conversation) {
            _state.update {
                it.copy(items = it.items.filter { c -> c.id != conversation.id }, deleting = false, deleted = true)
            }
        }

        /** The delete asked for on a talk's own page: the same as any delete here. */
        fun deleteById(id: String) {
            _state.value.items
                .firstOrNull { it.id == id }
                ?.let(::delete)
        }

        /** "Talk deleted" has been read: it goes away with the next thing the learner does. */
        fun noteSeen() {
            _state.update { it.copy(deleted = false) }
        }
    }
