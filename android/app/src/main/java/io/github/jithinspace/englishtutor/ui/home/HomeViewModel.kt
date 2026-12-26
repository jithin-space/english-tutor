package io.github.jithinspace.englishtutor.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.ConnectionNotice
import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.data.FocusArea
import io.github.jithinspace.englishtutor.data.Idea
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.data.Situation
import io.github.jithinspace.englishtutor.data.TutorRepository
import io.github.jithinspace.englishtutor.data.feedback.FeedbackRepository
import io.github.jithinspace.englishtutor.data.focus.FocusRepository
import io.github.jithinspace.englishtutor.data.profile.ProfileRepository
import io.github.jithinspace.englishtutor.data.settings.SessionLength
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

data class HomeUiState(
    val isConfigured: Boolean = true,
    /** Null until the first answer, and after a failed load. */
    val stats: PracticeStats? = null,
    val focusAreas: List<FocusArea> = emptyList(),
    /** Index of the focus area whose tip is open, or null. */
    val openArea: Int? = null,
    /** Server host to show "Connected to ..." for, right after Settings saved a working connection. */
    val connectedHost: String? = null,
    /** The learner's name from the profile; empty until it loads. */
    val name: String = "",
    /** The session lengths to offer, in minutes (from the server; 5, 10 and 15 from an older one). */
    val lengths: List<Int> = DEFAULT_LENGTHS,
    val selectedMinutes: Int = SessionLength.DEFAULT_MINUTES,
    /** Today's topic when the learner changed it; null: the tutor picks. */
    val topic: String? = null,
    /** A plan change in one sentence, told once. */
    val openingNote: String? = null,
    /** Up to three ideas from GET /opening; empty: show today's Start card. */
    val ideas: List<Idea> = emptyList(),
    /** Index in [ideas] of the main card; a tap on a card in "More ideas" swaps it in. */
    val mainIdea: Int = 0,
    /** Situation cards from GET /situations; empty when none loaded (the Change window then leaves them out). */
    val situations: List<Situation> = emptyList(),
    /** The card chosen in the Change window for today's session, or null. */
    val situation: Situation? = null,
    /** "Maya picks the topic" was chosen in the Change window: a surprise topic from the server's own list. */
    val surprise: Boolean = false,
    /** The newest past conversation (GET /conversations), or null: none yet, or not loaded. */
    val lastTalk: Conversation? = null,
    /** True once the suggestions and the last talk have each answered (or failed): Lily may now speak the page. */
    val openingAnswered: Boolean = false,
    val lastTalkAnswered: Boolean = false,
) {
    /** What Lily says on Home is known only when both have answered, so she speaks once and is not cut off. */
    val settled: Boolean get() = openingAnswered && lastTalkAnswered

    /**
     * The conversation the Continue card offers: the newest one, when it was cut off, for a learner who has not
     * picked something else for today. A conversation the learner ended on purpose is not offered again.
     */
    val continueCard: Conversation?
        get() = lastTalk?.takeIf { it.stoppedHalfway && topic == null && situation == null }

    /** The main card, or null when there are no ideas. */
    val main: Idea? get() = ideas.getOrNull(mainIdea)

    /** The other ideas, in order, under "More ideas". */
    val moreIdeas: List<Idea> get() = ideas.filterIndexed { index, _ -> index != mainIdea }

    /** A learner with no finished session yet: no streak, no skills, and a first-session button. */
    val isNewLearner: Boolean get() = stats?.totalSessions == 0
}

private val DEFAULT_LENGTHS = listOf(5, 10, 15)

/** Home waits this long for Lily's suggestion; a slower answer is not worth a late jump on the screen. */
private const val OPENING_TIMEOUT_MS = 3_000L

@HiltViewModel
class HomeViewModel
    @Suppress("LongParameterList") // Hilt injects each part on its own; there is nothing to group.
    @Inject
    constructor(
        private val repository: TutorRepository,
        focus: FocusRepository,
        settings: SettingsRepository,
        private val notice: ConnectionNotice,
        private val feedback: FeedbackRepository,
        private val profile: ProfileRepository,
        private val sessionLength: SessionLength,
    ) : ViewModel() {
        private var toldNote: String? = null
        private val _state = MutableStateFlow(HomeUiState())
        val state: StateFlow<HomeUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                settings.isConfigured.collect { configured -> _state.update { it.copy(isConfigured = configured) } }
            }
            viewModelScope.launch {
                notice.host.collect { host -> _state.update { it.copy(connectedHost = host) } }
            }
            viewModelScope.launch {
                sessionLength.selected.collect { minutes -> _state.update { it.copy(selectedMinutes = minutes) } }
            }
            viewModelScope.launch {
                focus.areas.collect { areas -> _state.update { it.copy(focusAreas = areas, openArea = null) } }
            }
        }

        /**
         * Reloads the streak (the screen calls this whenever it comes back into view). A failure keeps what is
         * shown, because the streak is nice to have, not essential.
         */
        fun refresh() {
            viewModelScope.launch {
                val result = repository.stats()
                if (result is Outcome.Success) _state.update { it.copy(stats = result.value) }
            }
            viewModelScope.launch {
                val loaded = profile.load()
                if (loaded is Outcome.Success) {
                    val offered = loaded.value.sessionMinutes.ifEmpty { DEFAULT_LENGTHS }
                    _state.update { it.copy(name = loaded.value.displayName, lengths = offered) }
                    // A length the server no longer offers would be refused when the session starts.
                    val kept = sessionLength.current()
                    val nearest = nearestLength(offered, kept)
                    if (nearest != kept) sessionLength.set(nearest)
                }
            }
            viewModelScope.launch { loadOpening() }
            viewModelScope.launch {
                // Optional: with no cards (old server, no network) the Change window just has two choices.
                val cards = (repository.situations() as? Outcome.Success)?.value
                if (cards != null) _state.update { it.copy(situations = cards) }
            }
            viewModelScope.launch {
                // Optional too: an old server or no network leaves Home as it was.
                val page = (repository.conversations() as? Outcome.Success)?.value
                _state.update {
                    val latest = if (page != null) page.items.firstOrNull() else it.lastTalk
                    it.copy(lastTalk = latest, lastTalkAnswered = true)
                }
            }
            // Feedback that could not go out earlier is tried again whenever Home comes back into view.
            viewModelScope.launch { feedback.flush() }
        }

        /**
         * Asks Lily what she suggests. It is quick and optional: after [OPENING_TIMEOUT_MS], on any failure, or from an
         * old server, Home just shows today's Start button.
         */
        private suspend fun loadOpening() {
            val result = withTimeoutOrNull(OPENING_TIMEOUT_MS) { repository.opening() }
            val opening = (result as? Outcome.Success)?.value
            // A reload that fails or is slow keeps the card that is shown, instead of flicking back to Start.
            if (opening == null && _state.value.ideas.isNotEmpty()) {
                _state.update { it.copy(openingAnswered = true) }
                return
            }
            val ideas = opening?.ideas.orEmpty()
            val note = opening?.note?.takeIf { ideas.isNotEmpty() && it != toldNote }
            _state.update { it.copy(openingNote = note, ideas = ideas, mainIdea = 0, openingAnswered = true) }
        }

        /** A tap on a card under "More ideas": it swaps with the main card, nothing starts. */
        fun swapIdea(id: String) {
            val index = _state.value.ideas.indexOfFirst { it.id == id }
            if (index >= 0) _state.update { it.copy(mainIdea = index) }
        }

        /** The learner acted on the suggestion (or its note): the note has been told and is not shown again. */
        fun noteTold() {
            toldNote = _state.value.openingNote ?: toldNote
        }

        fun dismissNotice() = notice.clear()

        fun selectMinutes(minutes: Int) {
            viewModelScope.launch { sessionLength.set(minutes) }
        }

        /** "Change": today's topic, or null to let the tutor pick again. */
        fun setTopic(topic: String?) {
            // Choosing in the Change list answers the suggestions: the topic line (or the tutor's pick) replaces them.
            _state.update {
                it.copy(
                    topic = topic,
                    situation = null,
                    surprise = false,
                    ideas = emptyList(),
                    mainIdea = 0,
                )
            }
        }

        /** "Change" > "{Tutor} picks the topic": today's session is a surprise topic; Start sends topic_mode random. */
        fun setSurprise() {
            _state.update {
                it.copy(
                    topic = null,
                    situation = null,
                    surprise = true,
                    ideas = emptyList(),
                    mainIdea = 0,
                )
            }
        }

        /** "Change" > a situation card: today's session is that role-play; it starts as suggestion `c:<id>`. */
        fun setSituation(situation: Situation) {
            _state.update {
                it.copy(
                    situation = situation,
                    topic = null,
                    surprise = false,
                    ideas = emptyList(),
                    mainIdea = 0,
                )
            }
        }

        fun closeArea() {
            _state.update { it.copy(openArea = null) }
        }

        /** Opens the tip of this area, or closes it when it is already open: only one is open at a time. */
        fun toggleArea(index: Int) {
            _state.update { it.copy(openArea = if (it.openArea == index) null else index) }
        }
    }

/** The offered length closest to [wanted]; the shorter one when two are equally close. */
internal fun nearestLength(
    offered: List<Int>,
    wanted: Int,
): Int = offered.sorted().minByOrNull { kotlin.math.abs(it - wanted) } ?: wanted
