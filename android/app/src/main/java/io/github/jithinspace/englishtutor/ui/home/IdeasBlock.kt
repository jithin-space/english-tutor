package io.github.jithinspace.englishtutor.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Idea
import io.github.jithinspace.englishtutor.ui.components.Chooser
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private val CardRadius = 16.dp
private val IconCircle = 40.dp

/** The line icon for the server's icon key (a closed list); an unknown key gets the neutral spark. */
@DrawableRes
internal fun ideaIcon(key: String): Int = IDEA_ICONS[key] ?: R.drawable.ic_sparkle

private val IDEA_ICONS =
    mapOf(
        "brief" to R.drawable.ic_briefcase,
        "people" to R.drawable.ic_users_three,
        "clock" to R.drawable.ic_clock,
        "bank" to R.drawable.ic_bank,
        "sun" to R.drawable.ic_sun,
        "book" to R.drawable.ic_book_open,
        "plane" to R.drawable.ic_airplane,
        "coffee" to R.drawable.ic_coffee,
        "chat" to R.drawable.ic_chat_text,
        // The situation cards (their own icons in the topic list).
        "standup" to R.drawable.ic_users_three,
        "interview" to R.drawable.ic_briefcase,
        "client" to R.drawable.ic_user,
        "airport" to R.drawable.ic_suitcase,
    )

/**
 * The tutor's first choice with its reason, and "Change" (the full list). Start talking below starts this one.
 * Neutral lifted fill and a 2 dp neutral edge (tokens v5): the one rose element on Home is the Start button.
 */
@Composable
internal fun MainIdeaCard(
    idea: Idea,
    onChange: () -> Unit,
    minutes: Int,
    onLength: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(CardRadius),
        color = TutorTheme.colors.chosenFill,
        border = BorderStroke(Chooser.BORDER_DP.dp, TutorTheme.colors.chosenEdge),
        modifier = modifier.fillMaxWidth(),
    ) {
        // 16 dp inside on every side. The Change button is 48 dp high for the touch, so the top of the card has no
        // padding of its own: the label sits 16 dp from the edge, and the icon starts at the label's line.
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.padding(start = Spacing.l, end = Spacing.l),
        ) {
            IdeaIconCircle(idea.icon, Modifier.padding(top = Spacing.m))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.home_ideas_label, tutorName()).uppercase(),
                        style = EyebrowStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    EdgeTextButton(onClick = onChange, atRight = true) {
                        Text(
                            stringResource(R.string.home_topic_change),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                Text(idea.title, style = RowTitleStyle, color = MaterialTheme.colorScheme.onBackground)
                if (idea.why.isNotBlank()) {
                    Text(idea.why, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LengthLine(minutes, onLength)
            }
        }
    }
}

/**
 * What the learner chose in the topic list, on Home: "YOU CHOSE", the choice, a line under it and the length. Same
 * card as the tutor's idea, without the icon. Start talking below starts it.
 */
@Composable
internal fun ChosenCard(
    title: String,
    line: String?,
    minutes: Int,
    onChange: () -> Unit,
    onLength: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(CardRadius),
        color = TutorTheme.colors.chosenFill,
        border = BorderStroke(Chooser.BORDER_DP.dp, TutorTheme.colors.chosenEdge),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = Spacing.l, end = Spacing.l)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_chose_label).uppercase(),
                    style = EyebrowStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                EdgeTextButton(onClick = onChange, atRight = true) {
                    Text(
                        stringResource(R.string.home_topic_change),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
            Text(title, style = RowTitleStyle, color = MaterialTheme.colorScheme.onBackground)
            if (!line.isNullOrBlank()) {
                Text(line, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LengthLine(minutes, onLength)
        }
    }
}

/** "5 minutes": the length the talk will have; a tap opens the window to change it (5, 10 or 15). */
@Composable
internal fun LengthLine(
    minutes: Int,
    onClick: () -> Unit,
) {
    val label = pluralStringResource(R.plurals.home_card_minutes, minutes, minutes)
    Text(
        label,
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.home_length_title),
                    onClick = onClick,
                ).wrapContentHeight(Alignment.CenterVertically),
    )
}

/** "MORE IDEAS" and up to two small cards in two equal columns. A tap swaps the card with the main one. */
@Composable
internal fun MoreIdeas(
    ideas: List<Idea>,
    onPick: (Idea) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (ideas.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            stringResource(R.string.home_more_ideas).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // At large text two narrow columns would cut the words: stack the cards, one per row, with no line limit.
        val stacked = LocalConfiguration.current.fontScale > STACK_ABOVE_SCALE
        if (stacked) {
            ideas.take(MORE_IDEAS_MAX).forEach { idea ->
                SmallIdeaCard(idea, { onPick(idea) }, Modifier.fillMaxWidth(), maxLines = Int.MAX_VALUE)
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Chooser.TileGap),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            ) {
                ideas.take(MORE_IDEAS_MAX).forEach { idea ->
                    SmallIdeaCard(idea, { onPick(idea) }, Modifier.weight(1f).fillMaxHeight())
                }
                if (ideas.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private const val MORE_IDEAS_MAX = 2
private const val STACK_ABOVE_SCALE = 1.3f

@Composable
private fun SmallIdeaCard(
    idea: Idea,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
) {
    val outline = MaterialTheme.colorScheme.outline
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .border(Chooser.BORDER_DP.dp, outline, RoundedCornerShape(CardRadius))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(Spacing.l),
    ) {
        IdeaIconCircle(idea.icon)
        Text(
            idea.title,
            style = RowTitleStyle.copy(fontSize = 14.sp, lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (idea.why.isNotBlank()) {
            Text(
                idea.why,
                style = SecondaryStyle.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun IdeaIconCircle(
    key: String,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(IconCircle).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
    ) {
        Icon(
            painterResource(ideaIcon(key)),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(20.dp),
        )
    }
}
