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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.data.Idea
import io.github.jithinspace.englishtutor.data.KeepWorking
import io.github.jithinspace.englishtutor.data.TodayWords
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.guide.SilenceWhileScrolling
import io.github.jithinspace.englishtutor.ui.guide.SoundButton
import io.github.jithinspace.englishtutor.ui.guide.soundBelowTitle
import io.github.jithinspace.englishtutor.ui.tabs.AvatarButton
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.PillShape
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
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
    onContinue: (Conversation) -> Unit,
    onOpenPast: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
    wordsModel: TodayWordsViewModel = hiltViewModel(),
    keepModel: KeepWorkingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val words by wordsModel.words.collectAsStateWithLifecycle()
    val keep by keepModel.focus.collectAsStateWithLifecycle()
    var choosingTopic by remember { mutableStateOf(false) }
    var showingDetails by remember { mutableStateOf(false) }
    // Home stays on the back stack during a session, so reload the streak when we come back to it.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
        wordsModel.refresh()
        keepModel.refresh()
    }
    // The body scrolls (large text); the tab bar below it stays fixed.
    val configuration = LocalConfiguration.current
    val largeText = configuration.fontScale > LARGE_TEXT
    // On a short screen or at large text the Start button is pinned under the scrolling part, so it never scrolls away.
    val pinStart = configuration.screenHeightDp < PIN_START_BELOW_DP || largeText
    val showStart = state.isConfigured
    val resume = state.continueCard
    val start = homeStart(state, viewModel, onStartSession, onContinue)
    val startText = startLabel(state)
    val scroll = rememberScrollState()
    SilenceWhileScrolling(scroll)
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = Spacing.page),
        ) {
            HomeTopRow(state.name, homeLine(state), onOpenSettings)
            state.connectedHost?.let { host ->
                Spacer(Modifier.height(Spacing.s))
                ConnectedNotice(host, onDismiss = viewModel::dismissNotice)
            }
            if (!state.isNewLearner) {
                Spacer(Modifier.height(Spacing.l))
                StreakBlock(state.stats, Modifier.entrance(1))
            }
            Spacer(Modifier.height(Spacing.xl))
            // Lily's face fills the free space on a tall screen at normal text size.
            if (!pinStart) HomeLily(hasIdeas = state.main != null)
            NextStep(
                state = state,
                words = words,
                keep = keep,
                onPractiseKeep = { title -> onStartSession(title, null) },
                onChange = { choosingTopic = true },
                onSelectMinutes = viewModel::selectMinutes,
                showStart = showStart && !pinStart,
                startText = startText,
                onStart = start,
                onPickIdea = { viewModel.swapIdea(it.id) },
                onOpenSettings = onOpenSettings,
                past = PastLinks(onDetails = { showingDetails = true }, onOpenPast = onOpenPast),
                modifier = Modifier.entrance(2),
            )
            Spacer(Modifier.height(Spacing.xl))
        }
        if (showStart && pinStart) PinnedStart(startText, onStart = start)
    }
    ContinueDetailsIfShown(showingDetails && resume != null, resume, onContinue, onOpenPast) { showingDetails = false }
    if (choosingTopic) {
        TopicSheet(
            title = stringResource(R.string.topic_sheet_title),
            // Cards are for a learner who has had a session; the first one is the tutor's pick.
            situations = if (state.isNewLearner) emptyList() else state.situations,
            currentTopic = state.topic,
            currentSituation = state.situation?.id,
            onSituation = { card ->
                choosingTopic = false
                viewModel.setSituation(card)
            },
            onChosen = { topic ->
                choosingTopic = false
                viewModel.setTopic(topic)
            },
            onDismiss = { choosingTopic = false },
        )
    }
}

/** What the big Start button does: continue a cut-off talk, start the chosen card, the main idea, or the topic. */
private fun homeStart(
    state: HomeUiState,
    viewModel: HomeViewModel,
    onStartSession: (topic: String?, suggestionId: String?) -> Unit,
    onContinue: (Conversation) -> Unit,
): () -> Unit =
    {
        val resume = state.continueCard
        val chosen = state.situation
        val main = state.main
        when {
            resume != null -> onContinue(resume)
            chosen != null -> onStartSession(null, chosen.suggestionId)
            main != null -> startIdea(viewModel, main, onStartSession)
            else -> onStartSession(state.topic, null)
        }
    }

@Composable
private fun startLabel(state: HomeUiState): String {
    val resume = state.continueCard
    return when {
        resume != null -> stringResource(R.string.home_continue_topic, shownTitle(resume))
        state.main?.kind == "resume" -> stringResource(R.string.home_continue_talking)
        else -> stringResource(R.string.home_start_talking)
    }
}

/** Lily's face, still, on a tall screen: 96 dp when ideas share the screen, else 140 dp (120 dp on a narrow one). */
@Composable
private fun HomeLily(hasIdeas: Boolean) {
    val configuration = LocalConfiguration.current
    if (configuration.screenHeightDp < LILY_MIN_SCREEN_DP) return
    val size =
        when {
            hasIdeas -> LILY_SIZE_IDEAS
            configuration.screenWidthDp <= NARROW_DP -> LILY_SIZE_NARROW
            else -> LILY_SIZE
        }
    Box(Modifier.fillMaxWidth().padding(bottom = Spacing.xl), contentAlignment = Alignment.Center) {
        LilyFace(size, animate = false)
    }
}

/** Starts the main idea: the server decides the topic from the id. */
private fun startIdea(
    viewModel: HomeViewModel,
    idea: Idea,
    onStartSession: (topic: String?, suggestionId: String?) -> Unit,
) {
    viewModel.noteTold()
    onStartSession(null, idea.id)
}

/** The greeting on the left, the avatar (Settings and account) on the right. */
@Composable
private fun HomeTopRow(
    name: String,
    line: String?,
    onOpenSettings: () -> Unit,
) {
    val below = soundBelowTitle()
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            // The avatar button adds 4 dp of air and a 4 dp offset: 4 dp here is 12 dp from the pill to the avatar.
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.s),
        ) {
            val who = name.trim()
            Text(
                text =
                    if (who.isEmpty()) {
                        stringResource(
                            R.string.home_hello,
                        )
                    } else {
                        stringResource(R.string.home_hi_named, who)
                    },
                style = DisplayStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).entrance(0),
            )
            if (!below) SoundButton("home", listOfNotNull(line))
            AvatarButton(onClick = onOpenSettings)
        }
        if (below) SoundButton("home", listOfNotNull(line))
    }
}

/** The one sentence Lily says on Home: the greeting and today's suggestion. Null until there is something to say. */
@Composable
private fun homeLine(state: HomeUiState): String? {
    if (!state.isConfigured || !state.settled) return null
    val who = state.name.trim()
    val title = state.continueCard?.let { shownTitle(it) } ?: state.main?.title
    return when {
        title == null && who.isEmpty() -> stringResource(R.string.voice_home_ready)
        title == null -> stringResource(R.string.voice_home_ready_named, who)
        who.isEmpty() -> stringResource(R.string.voice_home_idea, title)
        else -> stringResource(R.string.voice_home_idea_named, who, title)
    }
}

@Composable
private fun NextStep(
    state: HomeUiState,
    words: TodayWords?,
    keep: KeepWorking?,
    onPractiseKeep: (String) -> Unit,
    onChange: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    showStart: Boolean,
    startText: String,
    onStart: () -> Unit,
    onPickIdea: (Idea) -> Unit,
    onOpenSettings: () -> Unit,
    past: PastLinks,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        if (!state.isConfigured) {
            Text(
                text = stringResource(R.string.not_configured),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            PrimaryButton(text = stringResource(R.string.open_settings), onClick = onOpenSettings)
            return
        }
        val main = state.main
        val resume = state.continueCard
        if (resume != null) {
            ContinueCard(resume, past.onDetails)
        } else if (state.situation != null) {
            TopicLine(stringResource(R.string.home_situation, state.situation.title), onChange)
        } else if (main != null) {
            state.openingNote?.let {
                Text(it, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MainIdeaCard(main, onChange)
            // 24 dp from the main card to the label: the column's 16 dp plus 8 (alignment item 10).
            MoreIdeas(state.moreIdeas, onPickIdea, Modifier.padding(top = Spacing.s))
        } else {
            TopicLine(state.topic, onChange)
        }
        if (words != null && state.situation == null) WordsCard(words)
        if (keep != null && resume == null && state.situation == null) KeepWorkingCard(keep, onPractiseKeep)
        if (state.lastTalk != null) PastLink(past.onOpenPast)
        LengthPicker(state.lengths, state.selectedMinutes, onSelectMinutes)
        if (showStart) PrimaryButton(text = startText, onClick = onStart)
    }
}

/** The Start button under the scrolling part, with a line above it. */
@Composable
private fun PinnedStart(
    text: String,
    onStart: () -> Unit,
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        PrimaryButton(
            text = text,
            onClick = onStart,
            modifier = Modifier.padding(horizontal = Spacing.page, vertical = Spacing.l),
        )
    }
}

private const val LARGE_TEXT = 1.3f
private const val PIN_START_BELOW_DP = 700
private const val LILY_MIN_SCREEN_DP = 760
private val LILY_SIZE = 140.dp
private val LILY_SIZE_NARROW = 120.dp
private val LILY_SIZE_IDEAS = 96.dp
private const val NARROW_DP = 320

/** "Today with Lily: Meetings at work  Change": what the session will be about, and a way to change it. */
@Composable
private fun TopicLine(
    topic: String?,
    onChange: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            text = topic ?: stringResource(R.string.home_topic_pick, tutorName()),
            style = RowTitleStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        EdgeTextButton(onClick = onChange, atRight = true) {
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
