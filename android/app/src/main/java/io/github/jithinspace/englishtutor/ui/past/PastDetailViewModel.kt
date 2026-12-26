package io.github.jithinspace.englishtutor.ui.past

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.ConversationDetail
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.SummaryStatus
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.TutorRepository
import io.github.jithinspace.englishtutor.data.summary.SummarySource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The navigation argument: the id of the conversation to show. */
const val PAST_ID_ARG = "id"

enum class DetailProblem { Gone, LoadFailed }

data class PastDetailUiState(
    val detail: ConversationDetail? = null,
    val loading: Boolean = true,
    val problem: DetailProblem? = null,
    /** The saved summary of this talk; null for an old or unfinished talk (that part is simply left out). */
    val summary: SessionSummary? = null,
)

/**
 * One past conversation (#304): its summary (when one was saved) and its words, read only. The summary is only
 * read, never asked for: an old talk without one shows the words alone, and nothing new is made or paid for.
 */
@HiltViewModel
class PastDetailViewModel
    @Inject
    constructor(
        private val repository: TutorRepository,
        private val summarySource: SummarySource,
        handle: SavedStateHandle,
    ) : ViewModel() {
        val conversationId: String = handle.get<String>(PAST_ID_ARG).orEmpty()

        private val _state = MutableStateFlow(PastDetailUiState())
        val state: StateFlow<PastDetailUiState> = _state.asStateFlow()

        init {
            load()
        }

        /** The saved summary, if the server has one; any other answer (pending, failed, none) leaves it out. */
        private fun loadSummary() {
            viewModelScope.launch {
                val answer = summarySource.status(conversationId)
                val ready = (answer as? Outcome.Success)?.value as? SummaryStatus.Ready
                if (ready != null) _state.update { it.copy(summary = ready.summary) }
            }
        }

        fun load() {
            _state.update { it.copy(loading = true, problem = null) }
            viewModelScope.launch {
                when (val result = repository.conversation(conversationId)) {
                    is Outcome.Success -> {
                        _state.update { it.copy(detail = result.value, loading = false) }
                        loadSummary()
                    }
                    is Outcome.Failure ->
                        _state.update {
                            val gone = result.error == TutorError.SessionGone
                            it.copy(
                                loading = false,
                                problem = if (gone) DetailProblem.Gone else DetailProblem.LoadFailed,
                            )
                        }
                }
            }
        }
    }
