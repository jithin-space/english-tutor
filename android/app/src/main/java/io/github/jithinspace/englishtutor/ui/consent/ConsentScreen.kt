package io.github.jithinspace.englishtutor.ui.consent

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.guide.GuideClip
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.ONBOARDING_STEPS
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.StepProgress
import io.github.jithinspace.englishtutor.ui.guide.GuidePill
import io.github.jithinspace.englishtutor.ui.guide.GuidePillEnd
import io.github.jithinspace.englishtutor.ui.guide.GuideViewModel
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private const val LARGE_TEXT = 1.3f

/**
 * "How Lilibo uses your data" (#114, #266): five short lines, the approved full sentence one tap under each, two
 * separate ticks, and Continue pinned at the bottom. [withWelcome] is true when the questions follow, so the page is
 * step 1 of the onboarding line. [onDone] runs once the choice is saved. Back is the system Back: it leaves without
 * saving anything.
 */
@Composable
fun ConsentScreen(
    onDone: () -> Unit,
    withWelcome: Boolean = true,
    viewModel: ConsentViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    val guide: GuideViewModel = hiltViewModel()
    val openLine = state.open?.let { stringResource(it.full) }
    // Opening a line reads its full sentence when the spoken guide is On (spec 11); closing it reads nothing.
    LaunchedEffect(openLine) {
        openLine?.let { guide.pageOpened(GuideClip("consent_line", it, closing = false), autoRead = true) }
    }
    // At large text the ticks scroll with the points, so Continue never takes more than the lower part of the screen.
    val largeText = LocalConfiguration.current.fontScale > LARGE_TEXT
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page),
    ) {
        Spacer(Modifier.height(Spacing.m))
        if (withWelcome) StepProgress(filled = 1)
        ConsentTopRow(GuideClip("consent", consentSpokenText()))
        Spacer(Modifier.height(Spacing.s))
        Header(withWelcome)
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Points(state.open, viewModel::onTogglePoint)
            if (largeText) Choices(state, viewModel)
        }
        Footer(state, viewModel, showChoices = !largeText)
    }
}

/** What the tutor reads on this page: the title and the five short lines exactly as shown (the server adds the end). */
@Composable
private fun consentSpokenText(): String =
    (listOf(stringResource(R.string.consent_title)) + ConsentPoint.entries.map { stringResource(it.short) })
        .joinToString("\n")

/** Back (the system Back: leaves without saving) on the margin and the speaker pill in its fixed place. */
@Composable
private fun ConsentTopRow(clip: GuideClip) {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        EdgeTextButton(onClick = { dispatcher?.onBackPressed() }, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(
                painterResource(R.drawable.ic_arrow_left),
                contentDescription = null,
                modifier = Modifier.padding(end = 6.dp),
            )
            Text(stringResource(R.string.welcome_back), style = SecondaryStyle)
        }
        GuidePill(clip, modifier = Modifier.align(Alignment.CenterEnd).padding(end = GuidePillEnd))
    }
}

@Composable
private fun Header(withWelcome: Boolean) {
    Text(
        if (withWelcome) {
            stringResource(R.string.consent_eyebrow, 1, ONBOARDING_STEPS)
        } else {
            stringResource(R.string.consent_eyebrow_alone)
        },
        style = EyebrowStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.s))
    Text(
        stringResource(R.string.consent_title),
        style = DisplayStyle,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(Spacing.m))
}

@Composable
private fun Points(
    open: ConsentPoint?,
    onToggle: (ConsentPoint) -> Unit,
) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    ConsentPoint.entries.forEach { point ->
        PointRow(point, expanded = open == point, onClick = { onToggle(point) })
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun Footer(
    state: ConsentUiState,
    viewModel: ConsentViewModel,
    showChoices: Boolean,
) {
    Column(modifier = Modifier.padding(bottom = Spacing.s)) {
        if (showChoices) Choices(state, viewModel)
        if (!state.canContinue && !state.saving) {
            Text(
                stringResource(R.string.consent_choose_both),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.s),
            )
        }
        state.error?.let {
            Text(
                stringResource(R.string.consent_failed),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = Spacing.s).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(Spacing.m))
        PrimaryButton(
            text = stringResource(R.string.consent_continue),
            onClick = viewModel::onContinue,
            enabled = state.canContinue,
        )
    }
}

@Composable
private fun Choices(
    state: ConsentUiState,
    viewModel: ConsentViewModel,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.padding(top = Spacing.m)) {
        ChoiceRow(stringResource(R.string.consent_adult), state.adult, !state.saving, viewModel::onAdultChange)
        ChoiceRow(stringResource(R.string.consent_agree), state.agreed, !state.saving, viewModel::onAgreedChange)
    }
}

/** One point: icon, the short line, a caret; the whole row is the control and opens the full sentence under it. */
@Composable
private fun PointRow(
    point: ConsentPoint,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val stateText =
        stringResource(if (expanded) R.string.consent_row_open else R.string.consent_row_closed)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { stateDescription = stateText }
                .padding(vertical = Spacing.s),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(40.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            ) {
                Icon(
                    painterResource(point.icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                stringResource(point.short),
                style = RowTitleStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).padding(top = 8.dp),
            )
            Icon(
                painterResource(if (expanded) R.drawable.ic_caret_up else R.drawable.ic_caret_down),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp).size(20.dp),
            )
        }
        if (expanded) {
            Text(
                stringResource(point.full),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 40.dp + Spacing.m, end = 20.dp + Spacing.m, top = 4.dp),
            )
        }
    }
}

/** A tick choice in a bordered row, like the welcome choices: ink border and bold text once chosen. */
@Composable
private fun ChoiceRow(
    text: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
        border =
            BorderStroke(
                if (checked) 2.dp else 1.dp,
                if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
    ) {
        // The row is the control, so TalkBack reads one checkbox with the whole sentence.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = Spacing.s)) {
            Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
            Spacer(Modifier.size(Spacing.s))
            Text(
                text,
                style = RowTitleStyle,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}
