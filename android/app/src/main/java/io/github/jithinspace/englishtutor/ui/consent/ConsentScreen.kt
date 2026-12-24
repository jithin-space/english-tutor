package io.github.jithinspace.englishtutor.ui.consent

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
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
import io.github.jithinspace.englishtutor.ui.theme.LearnerWordsStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * "How Lilibo uses your data" (#114): what is recorded, what leaves the server, how to erase it, and two ticks.
 * [onDone] runs once the choice is saved. Back is the system Back: it leaves without saving anything.
 */
@Composable
fun ConsentScreen(
    onDone: () -> Unit,
    viewModel: ConsentViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.page),
    ) {
        Spacer(Modifier.height(Spacing.xl))
        Text(
            stringResource(R.string.consent_eyebrow),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(Spacing.s))
        Text(
            stringResource(R.string.consent_title),
            style = DisplayStyle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(Spacing.l))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            listOf(
                R.string.consent_voice,
                R.string.consent_ai,
                R.string.consent_keep,
                R.string.consent_operator,
                R.string.consent_erase,
            ).forEach { Point(stringResource(it)) }
        }
        Spacer(Modifier.height(Spacing.l))
        TickRow(stringResource(R.string.consent_adult), state.adult, !state.saving, viewModel::onAdultChange)
        TickRow(stringResource(R.string.consent_agree), state.agreed, !state.saving, viewModel::onAgreedChange)
        Spacer(Modifier.height(Spacing.l))
        state.error?.let {
            Text(
                stringResource(R.string.consent_failed),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = Spacing.m).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        PrimaryButton(
            text = stringResource(R.string.consent_continue),
            onClick = viewModel::onContinue,
            enabled = state.canContinue,
        )
        Spacer(Modifier.height(Spacing.m))
        Text(
            stringResource(R.string.consent_draft),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.l))
    }
}

@Composable
private fun Point(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.Top) {
        // A small accent dot, not a glyph, so the text lines up the same at any text size.
        Spacer(
            Modifier
                .padding(top = 10.dp)
                .size(6.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
        Text(text, style = LearnerWordsStyle, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun TickRow(
    text: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
    ) {
        // The row is the control, so TalkBack reads one checkbox with the whole sentence.
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.size(Spacing.m))
        Text(text, style = LearnerWordsStyle, color = MaterialTheme.colorScheme.onBackground)
    }
}
