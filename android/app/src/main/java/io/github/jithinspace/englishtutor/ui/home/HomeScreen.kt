package io.github.jithinspace.englishtutor.ui.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Suggestion
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.tabs.AvatarButton
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.PillShape
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import io.github.jithinspace.englishtutor.ui.topic.TopicSheet
import kotlinx.coroutines.delay
import java.time.LocalTime

@Composable
fun HomeScreen(
    onStartSession: (topic: String?, suggestionId: String?) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var choosingTopic by remember { mutableStateOf(false) }
    // Home stays on the back stack during a session, so reload the streak when we come back to it.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // The body scrolls (large text); the tab bar below it stays fixed.
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.page),
    ) {
        HomeTopRow(onOpenSettings)
        Greeting(state.name, state.isNewLearner, Modifier.entrance(0))
        state.connectedHost?.let { host ->
            Spacer(Modifier.height(Spacing.s))
            ConnectedNotice(host, onDismiss = viewModel::dismissNotice)
        }
        if (state.isNewLearner) {
            Text(
                stringResource(R.string.home_new_learner_line, tutorName()),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Spacer(Modifier.height(Spacing.l))
            StreakBlock(state.stats, Modifier.entrance(1))
        }
        Spacer(Modifier.height(Spacing.xl))
        NextStep(
            state = state,
            onChange = { choosingTopic = true },
            onSelectMinutes = viewModel::selectMinutes,
            onStart = { onStartSession(state.topic, null) },
            onAcceptSuggestion = { suggestion ->
                viewModel.noteTold()
                onStartSession(null, suggestion.id)
            },
            onNotNow = viewModel::dismissSuggestion,
            onOpenSettings = onOpenSettings,
            modifier = Modifier.entrance(2),
        )
        if (state.isNewLearner) {
            Text(
                stringResource(R.string.home_new_learner_hint),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.m),
            )
        } else {
            Spacer(Modifier.height(Spacing.xl))
            FocusAreas(
                areas = state.focusAreas,
                openArea = state.openArea,
                onOpen = viewModel::toggleArea,
                onClose = viewModel::closeArea,
                modifier = Modifier.entrance(3),
            )
        }
        Spacer(Modifier.height(Spacing.xl))
    }
    if (choosingTopic) {
        TopicSheet(
            title = stringResource(R.string.topic_sheet_title),
            onChosen = { topic ->
                choosingTopic = false
                viewModel.setTopic(topic)
            },
            onDismiss = { choosingTopic = false },
        )
    }
}

/** "LILIBO" in the accent colour on the left, the avatar (Settings and account) on the right. */
@Composable
private fun HomeTopRow(onOpenSettings: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.s),
    ) {
        Text(
            stringResource(R.string.home_eyebrow),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.primary,
        )
        AvatarButton(onClick = onOpenSettings)
    }
}

/**
 * The greeting, with the learner's name when the profile has one. The clock is read again on every resume: the app
 * can stay in memory overnight, and nothing else would make this text recompose.
 */
@Composable
private fun Greeting(
    name: String,
    isNewLearner: Boolean,
    modifier: Modifier = Modifier,
) {
    var hour by remember { mutableIntStateOf(LocalTime.now().hour) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hour = LocalTime.now().hour }
    val who = name.trim()
    val text =
        when {
            who.isEmpty() -> stringResource(greetingRes(hour))
            isNewLearner -> stringResource(R.string.home_hello_named, who)
            else -> stringResource(greetingNamedRes(hour), who)
        }
    Text(text, style = DisplayStyle, color = MaterialTheme.colorScheme.onBackground, modifier = modifier.fillMaxWidth())
}

@Composable
private fun NextStep(
    state: HomeUiState,
    onChange: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onStart: () -> Unit,
    onAcceptSuggestion: (Suggestion) -> Unit,
    onNotNow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        if (!state.isConfigured) {
            Text(
                text = stringResource(R.string.not_configured),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            PrimaryButton(text = stringResource(R.string.open_settings), onClick = onOpenSettings)
            return
        }
        val suggestion = state.suggestion
        if (suggestion != null) {
            LengthPicker(state.lengths, state.selectedMinutes, onSelectMinutes)
            SuggestionCard(suggestion, state.openingNote, { onAcceptSuggestion(suggestion) }, onNotNow)
            return
        }
        TopicLine(state.topic, onChange)
        LengthPicker(state.lengths, state.selectedMinutes, onSelectMinutes)
        PrimaryButton(
            text =
                if (state.isNewLearner) {
                    stringResource(R.string.home_start_first)
                } else {
                    stringResource(R.string.home_start_minutes, state.selectedMinutes)
                },
            onClick = onStart,
        )
    }
}

/** "Today with Lily: Meetings at work  Change": what the session will be about, and a way to change it. */
@Composable
private fun TopicLine(
    topic: String?,
    onChange: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            text =
                buildAnnotatedString {
                    append(stringResource(R.string.home_today_with, tutorName()))
                    append(" ")
                    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                        append(topic ?: stringResource(R.string.home_topic_pick, tutorName()))
                    }
                },
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onChange, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(
                stringResource(R.string.home_topic_change),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** 5, 10 or 15 minutes (the lengths the server offers): one is chosen, and the choice is kept. */
@Composable
private fun LengthPicker(
    lengths: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(PillShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp)
                .selectableGroup(),
    ) {
        lengths.forEach { minutes ->
            val on = minutes == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(PillShape)
                        .background(if (on) MaterialTheme.colorScheme.onBackground else Color.Transparent)
                        .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(minutes) }),
            ) {
                Text(
                    stringResource(R.string.home_minutes_short, minutes),
                    style = SecondaryStyle,
                    fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Normal,
                    color = if (on) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** "Connected to host", shown for 3 seconds after Settings saved a working connection. Tap to dismiss. */
@Composable
private fun ConnectedNotice(
    host: String,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(host) {
        delay(NOTICE_SHOWN_MS)
        onDismiss()
    }
    Text(
        text = stringResource(R.string.home_connected_to, host),
        style = SecondaryStyle,
        color = TutorTheme.colors.success,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onDismiss)
                .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private const val NOTICE_SHOWN_MS = 3_000L
