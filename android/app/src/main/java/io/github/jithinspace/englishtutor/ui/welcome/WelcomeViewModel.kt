package io.github.jithinspace.englishtutor.ui.welcome

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.profile.AgeGroup
import io.github.jithinspace.englishtutor.data.profile.Level
import io.github.jithinspace.englishtutor.data.profile.NameVoice
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.data.profile.ProfileRepository
import io.github.jithinspace.englishtutor.ui.profile.NameHearing
import io.github.jithinspace.englishtutor.ui.profile.soundIsAcceptable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Everything the welcome screens show. The answers survive the app being closed (see [WelcomeViewModel]). */
data class WelcomeUiState(
    val step: WelcomeStep = WelcomeStep.Name,
    val name: String = "",
    /** English letters for how the name sounds (#278); empty: said as written. */
    val nameSound: String = "",
    val goals: List<Goal> = emptyList(),
    /** What the learner typed for "Other" in the why step. */
    val otherGoal: String = "",
    val work: String = "",
    /** "Something else" is ticked: [work] is what the learner typed. */
    val workElse: Boolean = false,
    /** The tutor's name as chosen or typed; empty: not changed, the name the tutor already has. */
    val tutor: String = "",
    /** "Something else" is ticked on the tutor step: [tutor] is what the learner typed. */
    val tutorElse: Boolean = false,
    val level: Level? = null,
    val age: AgeGroup? = null,
    val skipped: Set<WelcomeStep> = emptySet(),
    val saving: Boolean = false,
    val failed: Boolean = false,
    /** Set when everything is saved: the first session opens on [firstTopic] (null: Lily's own greeting). */
    val done: Boolean = false,
    val firstTopic: String? = null,
    /** Continue was pressed with the required answer missing: the step shows what to choose (not saved). */
    val tried: Boolean = false,
) {
    /** Continue looks pressable on every step but the name; with an answer missing it explains instead of moving on. */
    val canPress: Boolean get() = canContinue || step != WelcomeStep.Name

    /** The red group border and "Choose one to continue": only after Continue was pressed without an answer. */
    val showError: Boolean get() = tried && !canContinue && step != WelcomeStep.Name

    /** What is wrong with the typed name, shown once something is typed; null when it is fine. */
    val nameProblem: NameProblem? get() = nameProblem(name)

    /** Whether Continue can be pressed on the current step. */
    val canContinue: Boolean
        get() =
            when (step) {
                WelcomeStep.Name -> isValidName(name) && soundIsAcceptable(nameSound)
                WelcomeStep.Tutor -> !tutorElse || tutorNameProblem(tutor) == null
                WelcomeStep.Why -> goals.isNotEmpty() && (Goal.Other !in goals || otherGoal.isNotBlank())
                WelcomeStep.Work -> work.isNotBlank()
                WelcomeStep.Level -> level != null
                WelcomeStep.Age -> age != null
                WelcomeStep.Guide -> !saving
            }
}

/**
 * The welcome flow: a name, then why, work, level, age range and a short guide. Only the name is required. Answers
 * are saved with the profile in one go at the end; until then they live in [SavedStateHandle], so leaving the app
 * half way does not lose them.
 */
@HiltViewModel
class WelcomeViewModel
    @Inject
    constructor(
        private val repository: ProfileRepository,
        private val handle: SavedStateHandle,
        voice: NameVoice,
    ) : ViewModel() {
        private val _state = MutableStateFlow(restore())
        val state: StateFlow<WelcomeUiState> = _state.asStateFlow()

        /** "Hear it" on the name step. */
        val hearing = NameHearing(voice, viewModelScope)

        /** True once the learner typed in the name field, so a late answer from the profile never replaces it. */
        private var nameEdited = false

        init {
            // Someone who already has a name (an existing install seeing the flow once) does not type it again.
            if (_state.value.name.isEmpty()) {
                viewModelScope.launch {
                    val profile = (repository.load() as? Outcome.Success)?.value
                    val known = profile?.displayName.orEmpty()
                    if (known.isNotBlank() && !nameEdited && _state.value.name.isEmpty()) {
                        change {
                            it.copy(
                                name = known.take(MAX_NAME_LENGTH + 1),
                                nameSound = profile?.nameSound.orEmpty(),
                            )
                        }
                    }
                }
            }
        }

        fun onNameSoundChange(value: String) {
            nameEdited = true
            hearing.reset()
            change { it.copy(nameSound = value.take(MAX_NAME_LENGTH + 1), failed = false) }
        }

        fun onNameChange(value: String) {
            nameEdited = true
            hearing.reset()
            change { it.copy(name = value.take(MAX_NAME_LENGTH + 1), failed = false) }
        }

        /** A tap on one of the offered tutor names. */
        fun pickTutor(name: String) = change { it.copy(tutor = name, tutorElse = false) }

        /** "Something else" opens the field for a name of the learner's own; ticked again it closes and forgets it. */
        fun toggleTutorElse() = change { it.copy(tutor = "", tutorElse = !it.tutorElse) }

        fun onTutorChange(value: String) = change { it.copy(tutor = value.take(MAX_TUTOR_NAME + 1)) }

        fun toggleGoal(goal: Goal) =
            change {
                val next =
                    when {
                        goal in it.goals -> it.goals - goal
                        it.goals.size < MAX_GOALS -> it.goals + goal
                        else -> it.goals
                    }
                it.copy(goals = next)
            }

        fun onOtherGoalChange(value: String) = change { it.copy(otherGoal = value.take(MAX_OTHER)) }

        fun onWorkChange(value: String) = change { it.copy(work = value.take(MAX_WORK)) }

        /** A tap on a suggested field: it replaces anything typed and closes "Something else". */
        fun pickWork(field: WorkField) = change { it.copy(work = field.value, workElse = false) }

        /** "Something else" opens its own field (empty) or, ticked again, closes it and forgets what was typed. */
        fun toggleWorkElse() = change { it.copy(work = "", workElse = !it.workElse) }

        /** A tap only selects: the learner moves on with Continue (or Skip). */
        fun pickLevel(level: Level) = change { it.copy(level = level) }

        fun pickAge(age: AgeGroup) = change { it.copy(age = age) }

        fun onContinue() {
            val current = _state.value
            if (!current.canContinue) {
                if (current.canPress) change { it.copy(tried = true) }
                return
            }
            if (current.step == WelcomeStep.Guide) finish() else advance()
        }

        /** "Skip": this step's answer is dropped and the flow moves on. The name cannot be skipped. */
        fun skip() {
            val step = _state.value.step
            if (step == WelcomeStep.Name || step == WelcomeStep.Guide) return
            change {
                val cleared =
                    when (step) {
                        WelcomeStep.Tutor -> it.copy(tutor = "", tutorElse = false)
                        WelcomeStep.Why -> it.copy(goals = emptyList(), otherGoal = "")
                        WelcomeStep.Work -> it.copy(work = "", workElse = false)
                        WelcomeStep.Level -> it.copy(level = null)
                        else -> it.copy(age = null)
                    }
                cleared.copy(skipped = it.skipped + step)
            }
            advance()
        }

        /** One step back; false on the first step, where the screen leaves the flow instead. */
        fun back(): Boolean {
            val step = _state.value.step
            if (step == WelcomeStep.Name) return false
            change { it.copy(step = WelcomeStep.entries[step.ordinal - 1], failed = false) }
            return true
        }

        fun retry() = finish()

        private fun advance() {
            val step = _state.value.step
            if (step == WelcomeStep.Guide) return
            change { it.copy(step = WelcomeStep.entries[step.ordinal + 1]) }
        }

        private fun finish() {
            val answers = _state.value
            if (answers.saving) return
            change { it.copy(saving = true, failed = false) }
            viewModelScope.launch {
                val loaded = repository.load() as? Outcome.Success
                val saved = loaded?.let { repository.save(mergeInto(it.value, answers)) }
                val told =
                    if (saved is Outcome.Success) {
                        repository.finishWelcome(
                            answeredSteps(answers),
                            skippedSteps(answers),
                        )
                    } else {
                        null
                    }
                if (told is Outcome.Success) {
                    _state.update { it.copy(saving = false, done = true, firstTopic = firstTopic(answers)) }
                } else {
                    _state.update { it.copy(saving = false, failed = true) }
                }
            }
        }

        private fun change(block: (WelcomeUiState) -> WelcomeUiState) {
            // The error belongs to one step and goes as soon as the answer is complete or the step changes.
            _state.update { old ->
                val next = block(old)
                next.copy(tried = next.tried && next.step == old.step && !next.canContinue)
            }
            save(_state.value)
        }

        private fun save(state: WelcomeUiState) {
            handle[KEY_STEP] = state.step.ordinal
            handle[KEY_NAME] = state.name
            handle[KEY_NAME_SOUND] = state.nameSound
            handle[KEY_GOALS] = ArrayList(state.goals.map { it.name })
            handle[KEY_OTHER] = state.otherGoal
            handle[KEY_WORK] = state.work
            handle[KEY_WORK_ELSE] = state.workElse
            handle[KEY_TUTOR] = state.tutor
            handle[KEY_TUTOR_ELSE] = state.tutorElse
            handle[KEY_LEVEL] = state.level?.wire
            handle[KEY_AGE] = state.age?.wire
            handle[KEY_SKIPPED] = ArrayList(state.skipped.map { it.name })
        }

        private fun restore() =
            WelcomeUiState(
                step = WelcomeStep.entries.getOrElse(handle[KEY_STEP] ?: 0) { WelcomeStep.Name },
                name = handle[KEY_NAME] ?: "",
                nameSound = handle[KEY_NAME_SOUND] ?: "",
                goals =
                    handle.get<ArrayList<String>>(KEY_GOALS).orEmpty().mapNotNull { n ->
                        Goal.entries.find {
                            it.name ==
                                n
                        }
                    },
                otherGoal = handle[KEY_OTHER] ?: "",
                work = handle[KEY_WORK] ?: "",
                workElse = handle[KEY_WORK_ELSE] ?: false,
                tutor = handle[KEY_TUTOR] ?: "",
                tutorElse = handle[KEY_TUTOR_ELSE] ?: false,
                level = Level.entries.find { it.wire == handle.get<String>(KEY_LEVEL) },
                age = AgeGroup.entries.find { it.wire == handle.get<String>(KEY_AGE) },
                skipped =
                    handle
                        .get<ArrayList<String>>(KEY_SKIPPED)
                        .orEmpty()
                        .mapNotNull { n -> WelcomeStep.entries.find { it.name == n } }
                        .toSet(),
            )

        private companion object {
            const val MAX_GOALS = 3
            const val MAX_WORK = 40
            const val MAX_OTHER = 40
            const val KEY_STEP = "step"
            const val KEY_NAME = "name"
            const val KEY_NAME_SOUND = "name_sound"
            const val KEY_GOALS = "goals"
            const val KEY_WORK = "work"
            const val KEY_WORK_ELSE = "work_else"
            const val KEY_TUTOR = "tutor"
            const val KEY_TUTOR_ELSE = "tutor_else"
            const val KEY_OTHER = "other_goal"
            const val KEY_LEVEL = "level"
            const val KEY_AGE = "age"
            const val KEY_SKIPPED = "skipped"
        }
    }

/** The loaded profile with the welcome answers on top; whatever the learner skipped stays as it was. */
internal fun mergeInto(
    profile: Profile,
    answers: WelcomeUiState,
) = profile.copy(
    displayName = answers.name.trim(),
    nameSound = answers.nameSound.trim(),
    tutorName = answers.tutor.trim().ifEmpty { profile.tutorName },
    goals = if (answers.goals.isEmpty()) profile.goals else topics(answers).joinToString(", "),
    jobDomain = answers.work.trim().ifEmpty { profile.jobDomain },
    level = answers.level ?: profile.level,
    ageGroup = answers.age ?: profile.ageGroup,
)

internal fun answeredSteps(answers: WelcomeUiState): List<String> =
    buildList {
        add(WelcomeStep.Name.wire)
        if (answers.goals.isNotEmpty()) add(WelcomeStep.Why.wire)
        if (answers.work.isNotBlank()) add(WelcomeStep.Work.wire)
        if (answers.level != null) add(WelcomeStep.Level.wire)
        if (answers.age != null) add(WelcomeStep.Age.wire)
        add(WelcomeStep.Guide.wire)
    }

internal fun skippedSteps(answers: WelcomeUiState): List<String> =
    listOf(WelcomeStep.Why, WelcomeStep.Work, WelcomeStep.Level, WelcomeStep.Age)
        .filter { it.wire !in answeredSteps(answers) }
        .map { it.wire }

/** The first session's topic, from "why" and "work"; null when "why" was skipped (Lily greets as usual). */
internal fun firstTopic(answers: WelcomeUiState): String? {
    val goal = topics(answers).firstOrNull() ?: return null
    val work = answers.work.trim()
    return (if (work.isEmpty()) goal else "$goal ($work)").take(MAX_TOPIC)
}

private const val MAX_TOPIC = 100

/** The topics Lily hears: each picked goal, with "Other" replaced by what the learner typed (dropped if empty). */
internal fun topics(answers: WelcomeUiState): List<String> =
    answers.goals.mapNotNull { goal ->
        if (goal == Goal.Other) answers.otherGoal.trim().ifEmpty { null } else goal.topic
    }
