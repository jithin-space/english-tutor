package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.ui.theme.ReplyLeadStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion

private const val TINT_ALPHA = 0.2f

/**
 * Lily's reply while she is saying it (#292). With the server's word times the word being said has a rose tint and an
 * underline, the words already said are in full contrast and the coming ones are grey. Without times, or with reduce
 * motion on, the sentence being said is tinted and has a rose bar on its left. Colour is never the only sign.
 * [liveText] ends with the sentence being said; everything before it is already said.
 */
@Composable
internal fun SayingReply(
    liveText: String,
    saying: SayingSentence,
    position: State<Int>,
) {
    val earlier = liveText.removeSuffix(saying.text).trim()
    if (saying.byWord && !rememberReduceMotion()) {
        WordByWord(earlier, saying, position)
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            if (earlier.isNotEmpty()) {
                Text(earlier, style = ReplyLeadStyle, color = MaterialTheme.colorScheme.onBackground)
            }
            SentenceBar(saying.text)
        }
    }
}

@Composable
private fun WordByWord(
    earlier: String,
    saying: SayingSentence,
    position: State<Int>,
) {
    val current by remember(saying) { derivedStateOf { saying.current(position.value) } }
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = TINT_ALPHA)
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val text =
        buildAnnotatedString {
            if (earlier.isNotEmpty()) append("$earlier ")
            saying.words.forEachIndexed { index, word ->
                val style =
                    when {
                        index < current -> SpanStyle()
                        index == current ->
                            SpanStyle(
                                background = tint,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Bold,
                            )
                        else -> SpanStyle(color = grey)
                    }
                withStyle(style) { append(word) }
                if (index < saying.words.lastIndex) append(" ")
            }
        }
    Text(text, style = ReplyLeadStyle, color = MaterialTheme.colorScheme.onBackground)
}

/** The fallback: the sentence being said, tinted, with a rose bar on its left. */
@Composable
private fun SentenceBar(sentence: String) {
    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        Text(
            sentence,
            style = ReplyLeadStyle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier =
                Modifier
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = TINT_ALPHA))
                    .padding(horizontal = Spacing.s),
        )
    }
}
