package io.github.jithinspace.englishtutor.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.profile.AgeGroup
import io.github.jithinspace.englishtutor.data.profile.Level
import io.github.jithinspace.englishtutor.data.profile.NameVoice
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.data.profile.ProfileRepository
import io.github.jithinspace.englishtutor.data.profile.Strictness
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Why loading or saving the profile failed, in the learner's terms. */
enum class ProfileProblem {
    /** No connection or the server did not answer. */
    Offline,

    /** The token is no longer valid or no server is set up. */
    Token,

    /** The server refused the values, or something else went wrong. */
    Other,
}

data class ProfileUiState(
    /** False until the current profile has been read: saving before that would clear what the server holds. */
    val loaded: Boolean = false,
    val loadProblem: ProfileProblem? = null,
    val displayName: String = "",
    /** English letters for how the name sounds (#278); empty: said as written. */
    val nameSound: String = "",
    val tutorName: String = "",
    val level: Level? = null,
    val strictness: Strictness? = null,
    val goals: String = "",
    val jobDomain: String = "",
    val nativeLanguage: String = "",
    /** Interests as typed, separated by commas. */
    val interestsText: String = "",
    val dailyTargetMinutes: Int? = null,
    /** Not edited here yet, but sent back on save: PUT replaces the whole profile. */
    val ageGroup: AgeGroup? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val saveProblem: ProfileProblem? = null,
)

internal const val MAX_INTERESTS = 10
internal const val MAX_INTEREST_CHARS = 30
internal const val MAX_NAME_CHARS = 50
internal const val MAX_TEXT_CHARS = 200

/** The interests typed as "cooking, football, travel": trimmed, no blanks or repeats, at most 10 of 30 characters. */
internal fun parseInterests(text: String): List<String> =
    text
        .split(',', '\n')
        .map { it.trim().take(MAX_INTEREST_CHARS) }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .take(MAX_INTERESTS)

/** The practice lengths offered anywhere in the app: 5, 10 and 15 minutes (longer ones cost more to run). */
internal val DAILY_TARGETS = listOf(5, 10, 15)

/** A saved goal from before this limit (up to 60) is shown, and saved again, as the nearest offered length. */
internal fun shownTarget(minutes: Int?): Int? = minutes?.coerceIn(DAILY_TARGETS.first(), DAILY_TARGETS.last())

/**
 * The learner's profile (#111). The whole profile is read first and the whole profile is sent back, because the
 * server clears any field that is left out of a save.
 */
@HiltViewModel
class ProfileViewModel
    @Inject
    constructor(
        private val repository: ProfileRepository,
        voice: NameVoice,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ProfileUiState())
        val state: StateFlow<ProfileUiState> = _state.asStateFlow()

        /** "Hear it" beside the name. */
        val hearing = NameHearing(voice, viewModelScope)

        init {
            load()
        }

        fun load() {
            _state.update { it.copy(loadProblem = null) }
            viewModelScope.launch {
                when (val result = repository.load()) {
                    is Outcome.Success -> _state.update { fill(it, result.value).copy(loaded = true) }
                    is Outcome.Failure -> _state.update { it.copy(loadProblem = problemOf(result.error)) }
                }
            }
        }

        fun edit(change: (ProfileUiState) -> ProfileUiState) {
            _state.update { change(it).copy(saved = false, saveProblem = null) }
        }

        fun save() {
            val current = _state.value
            // A spelling the voice cannot say would make the server refuse the whole profile.
            if (!current.loaded || current.saving || !soundIsAcceptable(current.nameSound)) return
            _state.update { it.copy(saving = true, saved = false, saveProblem = null) }
            viewModelScope.launch {
                when (val result = repository.save(toProfile(current))) {
                    is Outcome.Success -> _state.update { fill(it, result.value).copy(saving = false, saved = true) }
                    is Outcome.Failure ->
                        _state.update { it.copy(saving = false, saveProblem = problemOf(result.error)) }
                }
            }
        }

        private fun fill(
            state: ProfileUiState,
            profile: Profile,
        ) = state.copy(
            displayName = profile.displayName,
            nameSound = profile.nameSound,
            tutorName = profile.tutorName,
            level = profile.level,
            strictness = profile.strictness,
            goals = profile.goals,
            jobDomain = profile.jobDomain,
            nativeLanguage = profile.nativeLanguage,
            interestsText = profile.interests.joinToString(", "),
            dailyTargetMinutes = shownTarget(profile.dailyTargetMinutes),
            ageGroup = profile.ageGroup,
        )

        private fun toProfile(state: ProfileUiState) =
            Profile(
                displayName = state.displayName,
                nameSound = state.nameSound,
                tutorName = state.tutorName,
                level = state.level,
                strictness = state.strictness,
                goals = state.goals,
                jobDomain = state.jobDomain,
                nativeLanguage = state.nativeLanguage,
                interests = parseInterests(state.interestsText),
                dailyTargetMinutes = state.dailyTargetMinutes,
                ageGroup = state.ageGroup,
            )

        private fun problemOf(error: TutorError): ProfileProblem =
            when (error) {
                TutorError.Network, TutorError.Timeout -> ProfileProblem.Offline
                TutorError.Unauthorized, TutorError.NotConfigured -> ProfileProblem.Token
                else -> ProfileProblem.Other
            }
    }
