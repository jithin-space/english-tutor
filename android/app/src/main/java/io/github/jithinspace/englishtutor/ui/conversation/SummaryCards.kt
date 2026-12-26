package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.guide.SoundButton
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SchibstedGrotesk
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import androidx.compose.ui.text.TextStyle as ComposeTextStyle

private val FACE = 40.dp
private const val LARGE_TEXT = 1.3f

/**
 * The top row of the Summary: the tutor's face, "SESSION DONE" and the Sound button (icon only). At large text the
 * face is dropped so the words keep their room.
 */
@Composable
internal fun SummaryTopRow(voiceLines: List<String>) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (LocalConfiguration.current.fontScale <= LARGE_TEXT) LilyFace(FACE, animate = false)
        Text(
            stringResource(R.string.summary_done_eyebrow).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        // The page reads its own lines; the button shows the state and switches it on a tap.
        SoundButton("summary", voiceLines, ownsReading = true)
    }
}

/** What the tutor says about the talk: the first sentence in bold, the rest softer. */
@Composable
internal fun SummaryHeadline(
    text: String,
    modifier: Modifier = Modifier,
) {
    val (first, rest) = firstSentence(text)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = modifier.fillMaxWidth()) {
        Text(text = first, style = FirstSentenceStyle, color = MaterialTheme.colorScheme.onBackground)
        if (rest.isNotEmpty()) {
            Text(text = rest, style = RestSentenceStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val FirstSentenceStyle =
    ComposeTextStyle(
        fontFamily = SchibstedGrotesk,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    )
private val RestSentenceStyle =
    ComposeTextStyle(
        fontFamily = SchibstedGrotesk,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    )

/** Splits "Nice work. You spoke clearly." into the first sentence and the rest (empty when there is one sentence). */
internal fun firstSentence(text: String): Pair<String, String> {
    val trimmed = text.trim()
    val end = Regex("[.!?](\\s|$)").find(trimmed)?.range?.first ?: return trimmed to ""
    return trimmed.substring(0, end + 1) to trimmed.substring(end + 1).trim()
}

@Composable
internal fun SummaryCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            content()
        }
    }
}
