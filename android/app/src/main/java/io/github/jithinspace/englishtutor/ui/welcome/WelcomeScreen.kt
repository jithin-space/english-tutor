package io.github.jithinspace.englishtutor.ui.welcome

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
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
    LaunchedEffect(state.done) { if (state.done) onDone(state.firstTopic) }
    BackHandler { if (!viewModel.back()) onLeave() }
    // TalkBack and switch access cannot rely on a screen that moves on by itself: Continue stays there instead.
    val autoAdvance = !rememberAssistiveTechOn()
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
        ProgressSegments(state.step)
        BackRow(show = state.step != WelcomeStep.Name, onBack = { if (!viewModel.back()) onLeave() })
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            StepContent(state, viewModel, autoAdvance)
        }
        Footer(state, viewModel)
    }
}

@Composable
private fun rememberAssistiveTechOn(): Boolean {
    val context = LocalContext.current
    val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    return manager?.isTouchExplorationEnabled == true
}

/** Five segments for the five questions ("1 of 5" to "5 of 5"); the guide page after them shows all five filled. */
@Composable
private fun ProgressSegments(step: WelcomeStep) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        WelcomeStep.entries.filter { it != WelcomeStep.Guide }.forEach {
            val color =
                if (it.ordinal <= step.ordinal) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            Spacer(Modifier.weight(1f).height(3.dp).background(color))
        }
    }
}

@Composable
private fun BackRow(
    show: Boolean,
    onBack: () -> Unit,
) {
    Row(modifier = Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (show) {
            TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(
                    painterResource(R.drawable.ic_arrow_left),
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                )
                Text(stringResource(R.string.welcome_back), style = SecondaryStyle)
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
    Text(eyebrow, style = EyebrowStyle, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(Spacing.s))
    Text(
        title,
        style = DisplayStyle,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() },
    )
    if (help != null) {
        Spacer(Modifier.height(Spacing.s))
        Text(help, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(Spacing.l))
}

/** A short line that confirms a tap ("Getting there, got it."); read out politely, never taking focus. */
@Composable
internal fun Reaction(text: String?) {
    if (text != null) {
        Text(
            text,
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.m).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

private const val COMPACT_BELOW_DP = 600
private const val LARGE_TEXT = 1.3f

@Composable
private fun SkipButton(onSkip: () -> Unit) {
    TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.welcome_skip), style = SecondaryStyle)
    }
}

@Composable
private fun Footer(
    state: WelcomeUiState,
    viewModel: WelcomeViewModel,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = Spacing.s)) {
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
        val canSkip = state.step != WelcomeStep.Name && state.step != WelcomeStep.Guide
        val configuration = LocalConfiguration.current
        if (configuration.screenHeightDp < COMPACT_BELOW_DP || configuration.fontScale > LARGE_TEXT) {
            // A short phone or large text: one row, Skip at the left and Continue taking the rest, under a line.
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                modifier = Modifier.padding(top = Spacing.s),
            ) {
                if (canSkip) SkipButton(viewModel::skip)
                PrimaryButton(
                    text = continueText,
                    onClick = viewModel::onContinue,
                    enabled = state.canContinue,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            PrimaryButton(text = continueText, onClick = viewModel::onContinue, enabled = state.canContinue)
            if (canSkip) SkipButton(viewModel::skip) else Spacer(Modifier.height(48.dp))
        }
    }
}
