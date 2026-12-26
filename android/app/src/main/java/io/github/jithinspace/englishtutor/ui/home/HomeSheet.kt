package io.github.jithinspace.englishtutor.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Idea
import io.github.jithinspace.englishtutor.data.KeepWorking
import io.github.jithinspace.englishtutor.data.TodayWords
import io.github.jithinspace.englishtutor.ui.components.AppSheet
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** The windows the rows under MORE open, and the length window opened from the card. */
internal enum class HomeSheet { Ideas, Words, Keep, Length }

private val RowMinHeight = 64.dp

/**
 * "MORE": the things that used to compete with the Start button, as plain rows below it (Arjun, 26 Dec). Each opens its
 * own window; Past conversations opens its own page. A row shows only when it has something to show.
 */
@Composable
internal fun HomeMore(
    state: HomeUiState,
    words: TodayWords?,
    keep: KeepWorking?,
    onOpen: (HomeSheet) -> Unit,
    onOpenPast: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val quiet = state.continueCard == null && state.situation == null
    val ideas = quiet && state.main != null && state.moreIdeas.isNotEmpty()
    val showWords = words != null && state.situation == null
    val showKeep = keep != null && quiet
    val showPast = state.lastTalk != null
    if (listOf(ideas, showWords, showKeep, showPast).none { it }) return
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.home_more_label).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = Spacing.s).semantics { heading() },
        )
        if (ideas) {
            MoreRow(R.drawable.ic_shuffle, R.string.home_row_ideas, R.string.home_row_ideas_sub) {
                onOpen(HomeSheet.Ideas)
            }
        }
        if (showWords) {
            MoreRow(R.drawable.ic_pencil_simple, R.string.home_row_words, R.string.home_row_words_sub) {
                onOpen(HomeSheet.Words)
            }
        }
        if (showKeep) {
            MoreRow(R.drawable.ic_sparkle, R.string.home_row_keep, R.string.home_row_keep_sub) {
                onOpen(HomeSheet.Keep)
            }
        }
        if (showPast) MoreRow(R.drawable.ic_chat_text, R.string.home_row_past, R.string.home_row_past_sub, onOpenPast)
    }
}

@Composable
private fun MoreRow(
    @DrawableRes icon: Int,
    @StringRes title: Int,
    @StringRes subtitle: Int,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = RowMinHeight)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = Spacing.s),
    ) {
        Icon(
            painterResource(icon),
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(title), style = RowTitleStyle, color = MaterialTheme.colorScheme.onBackground)
            Text(stringResource(subtitle), style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            painterResource(R.drawable.ic_caret_right),
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** The window for [open]; nothing when it is null. Picking an idea or a length closes it and starts nothing. */
@Composable
internal fun HomeSheets(
    open: HomeSheet?,
    state: HomeUiState,
    words: TodayWords?,
    keep: KeepWorking?,
    onPickIdea: (Idea) -> Unit,
    onPractiseKeep: (String) -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    if (open == null) return
    AppSheet(onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.padding(horizontal = Spacing.page).padding(bottom = Spacing.l),
        ) {
            when (open) {
                HomeSheet.Ideas ->
                    MoreIdeas(state.moreIdeas, { idea ->
                        onPickIdea(idea)
                        onDismiss()
                    })
                HomeSheet.Words -> if (words != null) WordsCard(words)
                HomeSheet.Keep ->
                    if (keep != null) {
                        KeepWorkingCard(keep) { title ->
                            onDismiss()
                            onPractiseKeep(title)
                        }
                    }
                HomeSheet.Length -> {
                    Text(
                        stringResource(R.string.home_length_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    LengthPicker(state.lengths, state.selectedMinutes) { minutes ->
                        onSelectMinutes(minutes)
                        onDismiss()
                    }
                }
            }
        }
    }
}
