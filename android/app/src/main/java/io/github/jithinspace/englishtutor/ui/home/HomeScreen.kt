package io.github.jithinspace.englishtutor.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.topic.TopicSheet
import kotlinx.coroutines.delay
import java.time.LocalTime

@Composable
fun HomeScreen(
    onStartSession: (String?) -> Unit,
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
        Spacer(Modifier.height(Spacing.xl))
        Greeting(Modifier.entrance(0))
        state.connectedHost?.let { host ->
            Spacer(Modifier.height(Spacing.s))
            ConnectedNotice(host, onDismiss = viewModel::dismissNotice)
        }
        Spacer(Modifier.height(Spacing.l))
        StreakBlock(state.stats, Modifier.entrance(1))
        Spacer(Modifier.height(Spacing.xl))
        NextStep(
            configured = state.isConfigured,
            onStart = { choosingTopic = true },
            onOpenSettings = onOpenSettings,
            modifier = Modifier.entrance(2),
        )
        Spacer(Modifier.height(Spacing.xl))
        FocusAreas(
            areas = state.focusAreas,
            openArea = state.openArea,
            onOpen = viewModel::toggleArea,
            onClose = viewModel::closeArea,
            modifier = Modifier.entrance(3),
        )
        Spacer(Modifier.height(Spacing.xl))
    }
    if (choosingTopic) {
        TopicSheet(
            title = stringResource(R.string.topic_sheet_title),
            onChosen = { topic ->
                choosingTopic = false
                onStartSession(topic)
            },
            onDismiss = { choosingTopic = false },
        )
    }
}

/**
 * The greeting. There is no profile circle: until accounts exist the app does not know the learner's name,
 * and the tutor's initial there was read as the learner's own profile picture (#65).
 */
@Composable
private fun Greeting(modifier: Modifier = Modifier) {
    // Read the clock again on every resume: the app can stay in memory overnight, and nothing else
    // would make this text recompose, so it would keep last evening's greeting.
    var hour by remember { mutableIntStateOf(LocalTime.now().hour) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hour = LocalTime.now().hour }
    Text(
        text = stringResource(greetingRes(hour)),
        style = DisplayStyle,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun NextStep(
    configured: Boolean,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        if (!configured) {
            Text(
                text = stringResource(R.string.not_configured),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        PrimaryButton(
            text = stringResource(if (configured) R.string.start_session else R.string.open_settings),
            onClick = if (configured) onStart else onOpenSettings,
        )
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
