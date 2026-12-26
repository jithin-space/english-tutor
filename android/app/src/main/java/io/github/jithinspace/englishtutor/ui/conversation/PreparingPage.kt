package io.github.jithinspace.englishtutor.ui.conversation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.components.LoadingLine
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.progress.LateSummaryViewModel
import io.github.jithinspace.englishtutor.ui.tabs.AvatarViewModel
import io.github.jithinspace.englishtutor.ui.theme.PillShape
import io.github.jithinspace.englishtutor.ui.theme.SchibstedGrotesk
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.tutorName

/**
 * The page that fills the screen from the moment the session ends until the summary arrives (summary spec v2):
 * Maya's face, the kind words by rule, the numbers the app already knows (time, words, an empty ring that the Summary
 * fills), "Your talk is saved", and one line of what is happening. No talk behind it and no Back. After 20 s it says it
 * takes longer and offers Go to Home (the session is saved); on failure it offers Try again and Go to Home.
 */
@Composable
internal fun PreparingPage(
    viewModel: ConversationViewModel,
    onHome: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val late: LateSummaryViewModel = hiltViewModel()
    val name by hiltViewModel<AvatarViewModel>().name.collectAsStateWithLifecycle()
    // No way back into the talk: the session has ended.
    BackHandler(enabled = true) {}
    PreparingContent(
        state = state,
        name = name,
        onRetry = viewModel::retrySummary,
        onHome = {
            // The summary is still being made: Progress shows it when it is ready.
            viewModel.currentSessionId?.takeIf { state.summary == null }?.let {
                late.keepWaiting(it, sessionMinutes(state.frozenElapsedMillis))
            }
            onHome()
        },
    )
}

/** The page itself, from the state of the talk; nothing here reaches a server. */
@Composable
internal fun PreparingContent(
    state: ConversationUiState,
    name: String,
    onRetry: () -> Unit,
    onHome: () -> Unit,
) {
    val stage = preparingStage(state)
    val praise = praiseOf(state)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l, Alignment.CenterVertically),
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {}
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.page, vertical = Spacing.l),
    ) {
        LilyFace(PAGE_FACE, animate = false)
        PraiseLines(praise, name)
        if (praise != Praise.None) {
            PreparingFigures(state)
            SavedLine()
        }
        // A short talk is not listed in Progress: while it is slow, leaving would lose the summary, so no way out
        // until it has taken 90 seconds; then the way out comes with a warning.
        val short = state.learnerTurns < MIN_TURNS_THAT_COUNT
        val warn = short && stage == PreparingStage.Slow && state.summaryLong
        PreparingStatus(stage, short, warn)
        PreparingActions(
            stage,
            hideHome = short && stage == PreparingStage.Slow && !state.summaryLong,
            onRetry = onRetry,
            onHome = onHome,
        )
    }
}

private val PAGE_FACE = 96.dp
private val HeadlineStyle =
    TextStyle(fontFamily = SchibstedGrotesk, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp)
private val SavedStyle =
    TextStyle(fontFamily = SchibstedGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp)

/** The kind words, by rule: a headline and, for a whole session or a short talk, one line under it. */
@Composable
private fun PraiseLines(
    praise: Praise,
    name: String,
) {
    if (praise == Praise.None) return
    val headline =
        when {
            praise == Praise.Short -> stringResource(R.string.preparing_thanks)
            name.isBlank() -> stringResource(R.string.preparing_well_done_plain)
            else -> stringResource(R.string.preparing_well_done, name)
        }
    val line =
        when (praise) {
            Praise.WholeSession -> R.string.preparing_whole_session
            Praise.Short -> R.string.preparing_short_talk
            else -> null
        }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.widthIn(max = 360.dp),
    ) {
        Text(
            headline,
            style = HeadlineStyle,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (line != null) {
            Text(
                stringResource(line),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** The numbers card: time and words (when the app has every turn), and the ring that waits for the summary. */
@Composable
private fun PreparingFigures(state: ConversationUiState) {
    val elapsed = state.frozenElapsedMillis
    val time = talkTime(elapsed, sessionMinutes(elapsed))
    val words = state.learnerWords
    val spokenTime = stringResource(R.string.preparing_time_a11y, spokenDuration(elapsed ?: 0L))
    val spoken =
        if (words ==
            null
        ) {
            spokenTime
        } else {
            spokenTime + ", " + pluralStringResource(R.plurals.preparing_words_a11y, words, words)
        }
    SummaryCard(Modifier.widthIn(max = 480.dp).clearAndSetSemantics { contentDescription = spoken }) {
        FiguresRow(time, words) { PendingRing() }
    }
}

/** "Your talk is saved", with the one green tick of the page. */
@Composable
private fun SavedLine() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Icon(
            painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = TutorTheme.colors.success,
            modifier = Modifier.size(20.dp),
        )
        Text(
            stringResource(R.string.preparing_saved),
            style = SavedStyle,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

/** What is happening, in one polite line: Maya is writing, it takes longer, or it failed. */
@Composable
private fun PreparingStatus(
    stage: PreparingStage,
    short: Boolean,
    warn: Boolean,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.widthIn(max = 360.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        when (stage) {
            PreparingStage.Waiting -> LoadingLine(stringResource(R.string.preparing_writing, tutorName()))
            PreparingStage.Slow -> {
                StatusText(R.string.preparing_slow_title, strong = true)
                StatusText(if (short) R.string.preparing_slow_body_short else R.string.preparing_slow_body)
                if (warn) StatusText(R.string.preparing_may_be_lost)
            }
            PreparingStage.Failed -> {
                StatusText(R.string.preparing_failed_title, strong = true)
                StatusText(R.string.preparing_failed_body)
            }
        }
    }
}

@Composable
private fun StatusText(
    text: Int,
    strong: Boolean = false,
) {
    Text(
        stringResource(text),
        style = SecondaryStyle,
        fontWeight = if (strong) FontWeight.ExtraBold else null,
        color = if (strong) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PreparingActions(
    stage: PreparingStage,
    hideHome: Boolean,
    onRetry: () -> Unit,
    onHome: () -> Unit,
) {
    if (stage == PreparingStage.Waiting || hideHome) return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.widthIn(max = 360.dp),
    ) {
        if (stage == PreparingStage.Failed) {
            PrimaryButton(text = stringResource(R.string.end_session_try_again), onClick = onRetry)
        }
        OutlinedButton(
            onClick = onHome,
            shape = PillShape,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text(stringResource(R.string.preparing_home), fontWeight = FontWeight.ExtraBold)
        }
    }
}
