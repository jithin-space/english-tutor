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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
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
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

private val FaceSize = 88.dp

/** How long "Talk deleted" stays on the page. */
private const val DELETED_LINE_MILLIS = 4_000L

/**
 * Past conversations (#304): by date, each row with its topic, then "time · length". A tap opens the talk; the bin
 * is on the opened talk, and a swipe to the left on a row asks the same question. "Talk deleted" shows at the bottom.
 */
@Composable
fun PastConversationsScreen(
    onBack: () -> Unit,
    onStart: () -> Unit,
    onOpen: (Conversation) -> Unit,
    deleteRequest: String?,
    onDeleteHandled: () -> Unit,
    viewModel: PastConversationsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf<Conversation?>(null) }
    // A delete asked for on a conversation's own page arrives here, where the row is.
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
                else -> PastList(state, onOpen, { asking = it }, viewModel::loadMore, viewModel::load)
            }
        }
        if (state.deleted) {
            DeletedBar(Modifier.align(Alignment.BottomCenter))
            LaunchedEffect(state.deleted) {
                delay(DELETED_LINE_MILLIS)
                viewModel.noteSeen()
            }
        }
    }
    asking?.let { talk ->
        DeleteTalkSheet(
            onKeep = { asking = null },
            onDelete = {
                asking = null
                viewModel.delete(talk)
            },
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
    onOpen: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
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
            items(rows, key = { it.id }) { row -> PastRow(row, clock, onOpen, onDelete) }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastRow(
    row: Conversation,
    clock: PastClock,
    onOpen: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
) {
    val open = stringResource(R.string.past_open)
    val delete = stringResource(R.string.past_delete_this)
    val swipe =
        rememberSwipeToDismissBoxState(
            confirmValueChange = { target ->
                // The swipe only asks; the row stays until the learner has said yes.
                if (target == SwipeToDismissBoxValue.EndToStart) onDelete(row)
                false
            },
        )
    SwipeToDismissBox(
        state = swipe,
        enableDismissFromStartToEnd = false,
        backgroundContent = { SwipeBin(swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart) },
        modifier =
            Modifier.semantics {
                customActions =
                    listOf(
                        CustomAccessibilityAction(open) {
                            onOpen(row)
                            true
                        },
                        CustomAccessibilityAction(delete) {
                            onDelete(row)
                            true
                        },
                    )
            },
    ) {
        PastRowContent(row, clock, onOpen)
    }
}

@Composable
private fun SwipeBin(active: Boolean) {
    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier.fillMaxSize().padding(end = Spacing.m),
    ) {
        if (active) {
            Icon(painterResource(R.drawable.ic_trash), null, tint = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun PastRowContent(
    row: Conversation,
    clock: PastClock,
    onOpen: (Conversation) -> Unit,
) {
    val today = stringResource(R.string.past_today)
    val day = dayLabel(row.startedAt, clock, today, stringResource(R.string.past_yesterday))
    val minutes = pluralStringResource(R.plurals.past_minutes, wholeMinutes(row.minutes), wholeMinutes(row.minutes))
    val stopped = if (row.stoppedHalfway) stringResource(R.string.past_stopped) else null
    val meta =
        buildAnnotatedString {
            append(listOfNotNull(day, minutes).joinToString(" · "))
            if (stopped != null) {
                append(" · ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(stopped) }
            }
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .clickable(onClickLabel = stringResource(R.string.past_open)) { onOpen(row) }
                .heightIn(min = 64.dp)
                .padding(vertical = Spacing.s),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(row.title, style = RowTitleStyle.copy(fontWeight = FontWeight.Bold))
            Text(meta, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            painterResource(R.drawable.ic_caret_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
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

/** "Talk deleted": a quiet line at the bottom of the page for [DELETED_LINE_MILLIS]. No undo. */
@Composable
private fun DeletedBar(modifier: Modifier = Modifier) {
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
        Text(
            stringResource(R.string.past_deleted),
            style = SecondaryStyle,
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.m),
        )
    }
}
