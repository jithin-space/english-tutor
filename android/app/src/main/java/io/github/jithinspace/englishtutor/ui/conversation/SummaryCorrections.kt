package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.ErrorNote
import io.github.jithinspace.englishtutor.ui.components.BetterWayCard
import io.github.jithinspace.englishtutor.ui.guide.PageVoiceViewModel

private val PLAY = 36.dp
private val PLAY_TOUCH = 48.dp

/**
 * One mistake as an "A better way" card, the same card as on Practice: the learner's real sentence with the wrong
 * words struck through in grey and the right ones in bold, the pattern name under it, and a play button at the right.
 * A sentence that is very different from the better one shows both, one under the other.
 */
@Composable
internal fun CorrectionCard(
    note: ErrorNote,
    voicePage: String,
    model: PageVoiceViewModel = hiltViewModel(),
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val body = remember(note, ink, grey) { correctionBody(note, ink, grey) }
    BetterWayCard(
        said = note.example,
        better = note.fix,
        body = body,
        footer = note.pattern,
        trailing = { PlayButton(onClick = { model.sayNow(voicePage, note.fix) }) },
    )
}

internal fun correctionBody(
    note: ErrorNote,
    ink: Color,
    grey: Color,
): AnnotatedString {
    val diff = wordDiff(note.example, note.fix)
    if (differsALot(diff)) {
        return buildAnnotatedString {
            append(highlighted(diff.said, better = false, ink = ink, soft = grey))
            append("\n")
            append(highlighted(diff.better, better = true, ink = ink, soft = grey))
        }
    }
    return buildAnnotatedString {
        inlineDiff(diff).forEachIndexed { index, word ->
            if (index > 0) append(" ")
            when (word.kind) {
                InlineKind.Same -> append(word.text)
                InlineKind.Wrong ->
                    withStyle(
                        SpanStyle(color = grey, textDecoration = TextDecoration.LineThrough),
                    ) { append(word.text) }
                InlineKind.Right -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(word.text) }
            }
        }
    }
}

/** A 36 dp round button with a 48 dp touch area: says the better sentence, only when it is tapped. */
@Composable
private fun PlayButton(onClick: () -> Unit) {
    val label = stringResource(R.string.summary_hear_fix)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(PLAY_TOUCH)
                .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(PLAY).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
        ) {
            Icon(painterResource(R.drawable.ic_speaker_high), label, Modifier.size(20.dp))
        }
    }
}
