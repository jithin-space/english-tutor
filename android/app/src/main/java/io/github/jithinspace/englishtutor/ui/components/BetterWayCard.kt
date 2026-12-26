package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.LearnerWordsStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle

private val CARD_RADIUS = 16.dp
private val CARD_EDGE = 1.5.dp
private val CARD_ICON = 16.dp

/**
 * "A BETTER WAY": the words the learner said with the wrong ones struck through in grey, then the right ones in
 * bold. One card for Practice and the Summary. Practice shows the two fragments; the Summary passes a [body] with
 * the whole sentence and a [footer] (the pattern name). [trailing] is room for a button at the right (play).
 * Read as one thing by TalkBack: "A better way: right, not wrong".
 */
@Composable
fun BetterWayCard(
    said: String,
    better: String,
    modifier: Modifier = Modifier,
    body: AnnotatedString? = null,
    footer: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val spoken =
        if (footer == null) {
            stringResource(R.string.better_way_spoken, better, said)
        } else {
            stringResource(R.string.better_way_spoken_named, better, said, footer)
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .border(BorderStroke(CARD_EDGE, MaterialTheme.colorScheme.outline), RoundedCornerShape(CARD_RADIUS))
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f, fill = false)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.ic_pencil_simple), null, Modifier.size(CARD_ICON), tint = grey)
                Text(stringResource(R.string.better_way_label).uppercase(), style = EyebrowStyle, color = grey)
            }
            Text(
                body
                    ?: buildAnnotatedString {
                        withStyle(SpanStyle(color = grey, textDecoration = TextDecoration.LineThrough)) { append(said) }
                        append("  →  ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(better) }
                    },
                style = LearnerWordsStyle,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (footer != null) Text(footer, style = SecondaryStyle, color = grey)
        }
        trailing?.invoke()
    }
}
