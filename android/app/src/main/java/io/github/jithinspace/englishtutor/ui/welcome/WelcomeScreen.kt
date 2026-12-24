package io.github.jithinspace.englishtutor.ui.welcome

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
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
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * The welcome flow (#181): name, why, work, level, age range and a short guide. [onDone] runs once everything is
 * saved, with the topic of the first session (null: Lily greets as usual). [onLeave] is Back on the first step.
 */
@Composable
fun WelcomeScreen(
    onDone: (String?) -> Unit,
    onLeave: () -> Unit,
    viewModel: WelcomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val guide: GuideViewModel = hiltViewModel()
    LaunchedEffect(state.done) {
        if (state.done) {
            guide.finish()
            onDone(state.firstTopic)
        }
    }
    // A typed name with a number or symbol: the tutor says why, when the spoken guide is On (spec 11).
    val badLetters = state.step == WelcomeStep.Name && state.nameProblem == NameProblem.NotLetters
    LaunchedEffect(badLetters) { if (badLetters) guide.pageOpened(GuideClip("error_name_letters"), autoRead = true) }
    BackHandler { if (!viewModel.back()) onLeave() }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Spacing.page),
    ) {
        Spacer(Modifier.height(Spacing.m))
        // Consent was step 1: the questions are steps 2 to 6, and the guide page shows everything filled.
        StepProgress(filled = if (state.step == WelcomeStep.Guide) ONBOARDING_STEPS else state.step.ordinal + 2)
        TopRow(
            showBack = true,
            showSkip = state.step != WelcomeStep.Name && state.step != WelcomeStep.Guide,
            guide = GuideClip(state.step.guideKey),
            onBack = { if (!viewModel.back()) onLeave() },
            onSkip = viewModel::skip,
        )
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            StepContent(state, viewModel)
        }
        Footer(state, viewModel)
    }
}

/**
 * Back on the left margin and Skip on the right margin share one 48 dp row (join-flow spec 8 and 4c). The speaker pill
 * sits between them in a fixed place (its right edge 68 dp from the screen edge), so Skip keeps its place (spec 11).
 */
@Composable
private fun TopRow(
    showBack: Boolean,
    showSkip: Boolean,
    guide: GuideClip,
    onBack: () -> Unit,
    onSkip: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        if (showBack) {
            EdgeTextButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(
                    painterResource(R.drawable.ic_arrow_left),
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                )
                Text(stringResource(R.string.welcome_back), style = SecondaryStyle)
            }
        }
        GuidePill(guide, modifier = Modifier.align(Alignment.CenterEnd).padding(end = GuidePillEnd))
        if (showSkip) {
            EdgeTextButton(onClick = onSkip, atRight = true, modifier = Modifier.align(Alignment.CenterEnd)) {
                Text(stringResource(R.string.welcome_skip), style = SecondaryStyle)
            }
        }
    }
}

@Composable
internal fun StepHeader(
    eyebrow: String,
    title: String,
    help: String?,
) {
    // One block of a fixed height on every step, so the content starts at the same place (join-flow spec 10).
    Column(modifier = Modifier.fillMaxWidth().heightIn(min = HEADER_BLOCK_DP.dp)) {
        Text(eyebrow, style = EyebrowStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.s))
        Text(
            title,
            // Balanced lines, so a title never leaves one word alone on the second line (alignment item 6).
            style = DisplayStyle.copy(lineBreak = LineBreak.Heading),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        if (help != null) {
            Spacer(Modifier.height(Spacing.s))
            Text(help, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(Spacing.m))
}

private const val HEADER_BLOCK_DP = 130

@Composable
private fun Footer(
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = Spacing.footer)) {
        if (state.failed) {
            Text(
                stringResource(R.string.welcome_failed),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = Spacing.s).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        val continueText =
            stringResource(if (state.step == WelcomeStep.Guide) R.string.welcome_start else R.string.welcome_continue)
        PrimaryButton(text = continueText, onClick = viewModel::onContinue, enabled = state.canPress)
    }
}
