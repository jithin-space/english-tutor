package io.github.jithinspace.englishtutor.ui.profile

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.ChoiceListRow
import io.github.jithinspace.englishtutor.ui.components.ChoiceListSheet
import io.github.jithinspace.englishtutor.ui.welcome.Goal
import io.github.jithinspace.englishtutor.ui.welcome.OtherField

/** One row of a list in a window: its icon, its words, and the value it stands for. */
private data class Pick<T>(
    val value: T,
    val label: String,
    @DrawableRes val icon: Int? = null,
)

/** "Why do you practise?": the welcome's goals, up to three, with Other typed. Every tap is saved to the page. */
@Composable
internal fun GoalsSheet(
    text: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val picks = GOAL_OPTIONS.map { Pick(it, stringResource(it.label), it.icon) }
    ManySheet(
        title = stringResource(R.string.welcome_why_title),
        hint = stringResource(R.string.welcome_why_help),
        picks = picks,
        other = Pick(Unit, stringResource(Goal.Other.label), Goal.Other.icon),
        otherLabel = stringResource(R.string.welcome_other_label),
        max = MAX_GOALS_PICKED,
        initial = readMany(text, GOAL_OPTIONS) { it.topic },
        write = { writeMany(it, GOAL_OPTIONS) { goal -> goal.topic } },
        onChange = onChange,
        onDone = onDone,
    )
}

/** Interests: the list of the welcome style, up to ten, with Other typed. */
@Composable
internal fun InterestsSheet(
    text: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val picks = INTEREST_OPTIONS.map { Pick(it, stringResource(it.label)) }
    ManySheet(
        title = stringResource(R.string.profile_interests_title),
        hint = stringResource(R.string.profile_interests_hint),
        picks = picks,
        other = Pick(Unit, stringResource(R.string.choice_other), R.drawable.ic_pencil_simple),
        otherLabel = stringResource(R.string.profile_interests_other),
        max = MAX_INTERESTS,
        initial = readMany(text, INTEREST_OPTIONS) { it.value },
        write = { writeMany(it, INTEREST_OPTIONS) { interest -> interest.value } },
        onChange = onChange,
        onDone = onDone,
    )
}

/** Boxes to tick up to [max], a counter ("2 of 3"), and an Other row that opens a field. */
@Composable
private fun <T> ManySheet(
    title: String,
    hint: String,
    picks: List<Pick<T>>,
    other: Pick<*>,
    otherLabel: String,
    max: Int,
    initial: Many<T>,
    write: (Many<T>) -> String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    var answer by remember { mutableStateOf(initial) }

    fun update(next: Many<T>) {
        answer = next
        onChange(write(next))
    }
    val count = answer.chosen.size + if (answer.otherOpen) 1 else 0
    val full = count >= max
    ChoiceListSheet(
        title = title,
        hint = hint,
        counter = stringResource(R.string.welcome_why_count, count, max),
        onDone = onDone,
    ) {
        picks.forEach { pick ->
            val chosen = pick.value in answer.chosen
            ChoiceListRow(
                label = pick.label,
                chosen = chosen,
                multiple = true,
                icon = pick.icon,
                dimmed = full && !chosen,
                onClick = {
                    val next = if (chosen) answer.chosen - pick.value else answer.chosen + pick.value
                    update(answer.copy(chosen = next))
                },
            )
        }
        ChoiceListRow(
            label = other.label,
            chosen = answer.otherOpen,
            multiple = true,
            icon = other.icon,
            dimmed = full && !answer.otherOpen,
            onClick = { update(answer.copy(otherOpen = !answer.otherOpen)) },
        )
        if (answer.otherOpen) {
            OtherBox(otherLabel, answer.other) { update(answer.copy(other = it)) }
        }
    }
}

/** "What work do you do?": the welcome's eight fields with Something else typed. Old typed words are kept there. */
@Composable
internal fun WorkSheet(
    text: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val picks = WORK_OPTIONS.map { Pick(it, stringResource(it.label), it.icon) }
    OneSheet(
        title = stringResource(R.string.profile_work_title),
        hint = stringResource(R.string.profile_work_hint),
        picks = picks,
        other = Pick(Unit, stringResource(R.string.welcome_work_else), R.drawable.ic_pencil_simple),
        otherLabel = stringResource(R.string.welcome_work_label),
        initial = readOne(text, WORK_OPTIONS) { it.value },
        write = { writeOne(it) { field -> field.value } },
        onChange = onChange,
        onDone = onDone,
    )
}

/** Your first language: seven languages and Other typed. */
@Composable
internal fun LanguageSheet(
    text: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val picks = LANGUAGE_OPTIONS.map { Pick(it, stringResource(it.label)) }
    OneSheet(
        title = stringResource(R.string.profile_language_title),
        hint = stringResource(R.string.profile_language_hint),
        picks = picks,
        other = Pick(Unit, stringResource(R.string.choice_other), R.drawable.ic_pencil_simple),
        otherLabel = stringResource(R.string.profile_language),
        initial = readOne(text, LANGUAGE_OPTIONS) { it.value },
        write = { writeOne(it) { language -> language.value } },
        onChange = onChange,
        onDone = onDone,
    )
}

/** One tick, and an "else" row that opens a field. Tapping the ticked row again clears it. */
@Composable
private fun <T> OneSheet(
    title: String,
    hint: String,
    picks: List<Pick<T>>,
    other: Pick<*>,
    otherLabel: String,
    initial: One<T>,
    write: (One<T>) -> String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    var answer by remember { mutableStateOf(initial) }

    fun update(next: One<T>) {
        answer = next
        onChange(write(next))
    }
    ChoiceListSheet(title = title, hint = hint, onDone = onDone) {
        picks.forEach { pick ->
            val chosen = !answer.otherOpen && answer.chosen == pick.value
            ChoiceListRow(
                label = pick.label,
                chosen = chosen,
                multiple = false,
                icon = pick.icon,
                onClick = { update(if (chosen) One() else One(chosen = pick.value)) },
            )
        }
        ChoiceListRow(
            label = other.label,
            chosen = answer.otherOpen,
            multiple = false,
            icon = other.icon,
            onClick = { update(if (answer.otherOpen) One() else One(otherOpen = true)) },
        )
        if (answer.otherOpen) {
            OtherBox(otherLabel, answer.other) { update(answer.copy(other = it)) }
        }
    }
}

@Composable
private fun OtherBox(
    label: String,
    value: String,
    onChange: (String) -> Unit,
) {
    // Words typed before this list existed may be longer than the new limit: they are shown whole until edited.
    val limit = maxOf(MAX_OTHER_CHARS, value.length)
    OtherField(
        value = value,
        onChange = { onChange(it.take(limit)) },
        label = label,
        max = limit,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

private const val MAX_OTHER_CHARS = 40
