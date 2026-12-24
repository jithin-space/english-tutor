package io.github.jithinspace.englishtutor.ui.consent

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.consent.Keeps
import io.github.jithinspace.englishtutor.data.consent.withTutor
import io.github.jithinspace.englishtutor.data.guide.GuideClip
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.ONBOARDING_STEPS
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.StepProgress
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import kotlinx.coroutines.launch

/**
 * "What Lilibo keeps" as the consent page (#261, notice 3): the ten things in plain words, "Who sees it" and the
 * "Always" line on the page itself, so nobody can agree without having seen them. The bottom says "Keep reading"
 * (not a choice) until the end of the page; there it becomes "I agree", with "Not now" under it. The 18+ tick sits
 * at the end of the page. The version saved is [Keeps.version], the version of the words that were shown.
 */
@Composable
internal fun KeepsConsentPage(
    keeps: Keeps,
    state: ConsentUiState,
    viewModel: ConsentViewModel,
    withWelcome: Boolean,
) {
    val scroll = rememberScrollState()
    val atEnd by remember { derivedStateOf { !scroll.canScrollForward } }
    // Once the end has been reached, "I agree" stays. The bottom bar is taller with "I agree" and "Not now" than with
    // "Keep reading", so without this the page would shrink, no longer be at its end, and flip back and forth.
    var reachedEnd by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(atEnd) { if (atEnd) reachedEnd = true }
    val tutor = tutorName()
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
        val spoken = (listOf(stringResource(R.string.keeps_title)) + keeps.items.map { it.title.withTutor(tutor) })
        ConsentTopRow(GuideClip("consent", spoken.joinToString("\n")))
        Column(modifier = Modifier.weight(1f).verticalScroll(scroll)) {
            KeepsHeader(keeps, withWelcome, state.details, viewModel::onToggleDetails)
            KeepsList(keeps, state.details)
            Spacer(Modifier.height(Spacing.m))
            WhoSeesAndAlways(keeps)
            Spacer(Modifier.height(Spacing.m))
            ChoiceRow(stringResource(R.string.consent_adult), state.adult, !state.saving, viewModel::onAdultChange)
            Spacer(Modifier.height(Spacing.m))
        }
        KeepsFooter(state, reachedEnd, viewModel, scroll)
    }
}

@Composable
private fun KeepsHeader(
    keeps: Keeps,
    withWelcome: Boolean,
    details: Boolean,
    onToggleDetails: () -> Unit,
) {
    Spacer(Modifier.height(Spacing.s))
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
        stringResource(R.string.keeps_title),
        style = DisplayStyle,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() },
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            stringResource(R.string.keeps_subtitle, keeps.items.size),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        EdgeTextButton(onClick = onToggleDetails) {
            Text(
                stringResource(if (details) R.string.keeps_hide_details else R.string.keeps_see_details),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    Spacer(Modifier.height(Spacing.s))
}

/** "Keep reading" (grey, not a choice) until the page is at its end; then "I agree" and "Not now". */
@Composable
private fun KeepsFooter(
    state: ConsentUiState,
    atEnd: Boolean,
    viewModel: ConsentViewModel,
    scroll: ScrollState,
) {
    val scope = rememberCoroutineScope()
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Column(modifier = Modifier.padding(bottom = Spacing.s), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(Spacing.s))
        if (!atEnd) {
            OutlinedButton(
                onClick = { scope.launch { scroll.animateScrollTo(scroll.maxValue) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(
                    stringResource(R.string.keeps_keep_reading) + " ↓",
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                stringResource(R.string.keeps_agree_appears),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.s),
            )
        } else {
            if (!state.adult) {
                Text(
                    stringResource(R.string.keeps_adult_first),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Spacing.s),
                )
            }
            state.error?.let {
                Text(
                    stringResource(R.string.consent_failed),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = Spacing.s).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            PrimaryButton(
                text = stringResource(R.string.keeps_agree),
                onClick = viewModel::onContinue,
                enabled = state.canContinue,
            )
            EdgeTextButton(onClick = { back?.onBackPressed() }) {
                Text(
                    stringResource(R.string.keeps_not_now),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
