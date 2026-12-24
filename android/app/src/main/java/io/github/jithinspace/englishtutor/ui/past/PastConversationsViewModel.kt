package io.github.jithinspace.englishtutor.ui.past

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** How long "Conversation deleted" offers Undo before the server is asked to delete. */
const val UNDO_MILLIS = 8_000L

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
    /** The conversation just removed from the list, still undoable. */
    val undoable: Conversation? = null,
) {
    val isEmpty: Boolean get() = !loading && problem == null && items.isEmpty() && undoable == null
}

/**
 * Past conversations (#304): the list, paged by date, and delete. A delete takes the row away at once and keeps the
 * server call for [UNDO_MILLIS]; Undo within that time puts the row back and nothing reaches the server. Leaving the
 * page sends a waiting delete at once, because the learner has already seen it as done.
 */
@HiltViewModel
class PastConversationsViewModel
    @Inject
    constructor(
        private val repository: TutorRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(PastUiState())
        val state: StateFlow<PastUiState> = _state.asStateFlow()

        /** Lives past this screen so a delete that was not undone still reaches the server. */
        internal var deleteScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var undoJob: Job? = null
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

        fun delete(conversation: Conversation) {
            flushDelete()
            _state.update { it.copy(items = it.items - conversation, undoable = conversation, problem = null) }
            undoJob =
                viewModelScope.launch {
                    delay(UNDO_MILLIS)
                    flushDelete()
                }
        }

        /** The delete asked for on a conversation's own page: the same row-away-with-Undo as any delete here. */
        fun deleteById(id: String) {
            _state.value.items
                .firstOrNull { it.id == id }
                ?.let(::delete)
        }

        fun undo() {
            val back = _state.value.undoable ?: return
            undoJob?.cancel()
            undoJob = null
            _state.update { state ->
                state.copy(items = (state.items + back).sortedByDescending { it.startedAt }, undoable = null)
            }
        }

        /** Sends the waiting delete now (the time is up, another delete came, or the page is closing). */
        fun flushDelete() {
            val waiting = _state.value.undoable ?: return
            undoJob?.cancel()
            undoJob = null
            _state.update { it.copy(undoable = null) }
            deleteScope.launch {
                if (repository.deleteConversation(waiting.id) is Outcome.Failure) {
                    // Not deleted (a session may be running): the row comes back and says so.
                    _state.update { state ->
                        state.copy(
                            items = (state.items + waiting).sortedByDescending { it.startedAt },
                            problem = PastProblem.DeleteFailed,
                        )
                    }
                }
            }
        }

        override fun onCleared() {
            flushDelete()
        }
    }
