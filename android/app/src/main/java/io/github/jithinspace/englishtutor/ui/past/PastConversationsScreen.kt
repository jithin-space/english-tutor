package io.github.jithinspace.englishtutor.ui.past

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import java.time.Instant
import java.time.ZoneId

private val FaceSize = 88.dp
private val BarWidth = 96.dp
private val BarHeight = 4.dp

/**
 * Past conversations (#304): by date, each row with its topic, day, length, a small talking bar and Continue. Delete
 * lives on a conversation's own page; its Undo shows here, at the bottom.
 */
@Composable
fun PastConversationsScreen(
    onBack: () -> Unit,
    onContinue: (Conversation) -> Unit,
    onStart: () -> Unit,
    onOpen: (Conversation) -> Unit,
    deleteRequest: String?,
    onDeleteHandled: () -> Unit,
    viewModel: PastConversationsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // A delete asked for on a conversation's own page arrives here, where Undo is.
    LaunchedEffect(deleteRequest, state.loading) {
        if (deleteRequest != null && !state.loading) {
            viewModel.deleteById(deleteRequest)
            onDeleteHandled()
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            PastTopBar(onBack)
            when {
                state.loading -> Unit
                state.isEmpty -> EmptyPast(onStart)
                state.items.isEmpty() && state.problem == PastProblem.LoadFailed ->
                    PastProblemLine(PastProblem.LoadFailed, onRetry = viewModel::load)
                else -> PastList(state, onContinue, onOpen, viewModel::loadMore, viewModel::load)
            }
        }
        UndoBar(
            visible = state.undoable != null,
            onUndo = viewModel::undo,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun PastTopBar(onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Spacing.backStart)) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_arrow_left), stringResource(R.string.past_back))
        }
        Text(
            stringResource(R.string.past_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun PastList(
    state: PastUiState,
    onContinue: (Conversation) -> Unit,
    onOpen: (Conversation) -> Unit,
    onEnd: () -> Unit,
    onRetry: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val clock = remember(state.items, locale) { PastClock(Instant.now(), ZoneId.systemDefault(), locale) }
    val groups = remember(state.items, clock) { groupConversations(state.items, clock) }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = Spacing.page, vertical = Spacing.m),
        modifier = Modifier.fillMaxSize(),
    ) {
        groups.forEach { (group, rows) ->
            item(key = "head-$group") { GroupHeading(group) }
            items(rows, key = { it.id }) { row -> PastRow(row, clock, onContinue, onOpen) }
        }
        item(key = "end") {
            if (state.problem != null) PastProblemLine(state.problem, onRetry)
            if (state.moreFailed) {
                MoreFailedLine(onTryAgain = onEnd)
            } else {
                // The end of the list is in view: the next 20 come.
                LaunchedEffect(state.nextBefore, state.items.size) { onEnd() }
            }
            Box(Modifier.height(96.dp))
        }
    }
}

@Composable
private fun MoreFailedLine(onTryAgain: () -> Unit) {
    Column(modifier = Modifier.padding(vertical = Spacing.m)) {
        Text(
            stringResource(R.string.past_more_failed),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.error,
        )
        EdgeTextButton(onClick = onTryAgain) { Text(stringResource(R.string.past_retry)) }
    }
}

@Composable
private fun GroupHeading(group: PastGroup) {
    val text =
        when (group) {
            PastGroup.Today -> R.string.past_group_today
            PastGroup.ThisWeek -> R.string.past_group_week
            PastGroup.Earlier -> R.string.past_group_earlier
        }
    Text(
        stringResource(text).uppercase(),
        style = EyebrowStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.l, bottom = Spacing.s).semantics { heading() },
    )
}

@Composable
private fun PastRow(
    row: Conversation,
    clock: PastClock,
    onContinue: (Conversation) -> Unit,
    onOpen: (Conversation) -> Unit,
) {
    val today = stringResource(R.string.past_today)
    val day = dayLabel(row.startedAt, clock, today, stringResource(R.string.past_yesterday))
    val minutes = pluralStringResource(R.plurals.past_minutes, wholeMinutes(row.minutes), wholeMinutes(row.minutes))
    val meta = listOfNotNull(day, minutes, if (row.stoppedHalfway) stringResource(R.string.past_stopped) else null)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = Spacing.s),
    ) {
        Column(
            modifier = Modifier.weight(1f).clickable(onClickLabel = stringResource(R.string.past_read)) { onOpen(row) },
        ) {
            Text(row.title, style = RowTitleStyle)
            Text(
                meta.joinToString(" · "),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TalkingBar(row)
        }
        OutlinedButton(
            onClick = { onContinue(row) },
            modifier = Modifier.widthIn(min = 48.dp).height(48.dp),
        ) {
            Text(stringResource(R.string.past_continue), style = SecondaryStyle)
        }
    }
}

@Composable
private fun TalkingBar(row: Conversation) {
    val share = shareOf(row) ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.padding(top = 4.dp),
    ) {
        val track = MaterialTheme.colorScheme.outlineVariant
        Row(modifier = Modifier.width(BarWidth).height(BarHeight).background(track, CircleShape)) {
            if (share > 0f) {
                val fill = MaterialTheme.colorScheme.onSurface
                Box(Modifier.weight(share).height(BarHeight).background(fill, CircleShape))
            }
            if (share < 1f) Box(Modifier.weight(1f - share).height(BarHeight))
        }
        Text(
            stringResource(R.string.past_you_share, (share * 100).toInt()),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyPast(onStart: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = Spacing.page)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m, Alignment.CenterVertically),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            LilyFace(size = FaceSize, animate = false)
            Text(stringResource(R.string.past_empty_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.past_empty_body, tutorName()),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        PrimaryButton(stringResource(R.string.past_start), onStart, Modifier.padding(bottom = Spacing.l))
    }
}

@Composable
private fun PastProblemLine(
    problem: PastProblem,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = Spacing.page, vertical = Spacing.m)) {
        Text(
            stringResource(
                if (problem == PastProblem.LoadFailed) R.string.past_load_failed else R.string.past_delete_failed,
            ),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.error,
        )
        if (problem == PastProblem.LoadFailed) {
            EdgeTextButton(onClick = onRetry) { Text(stringResource(R.string.past_retry)) }
        }
    }
}

/** "Conversation deleted" with Undo for [UNDO_MILLIS], a quiet bar at the bottom of the page. */
@Composable
private fun UndoBar(
    visible: Boolean,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = MaterialTheme.shapes.medium,
        modifier =
            modifier
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page, vertical = Spacing.m)
                .fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(start = Spacing.m, end = Spacing.s),
        ) {
            Text(stringResource(R.string.past_deleted), style = SecondaryStyle, modifier = Modifier.weight(1f))
            EdgeTextButton(onClick = onUndo, atRight = true) {
                Text(stringResource(R.string.past_undo), color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}
