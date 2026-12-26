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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.ui.theme.MayaTextStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme

/**
 * Her reply while she is saying it: the words already said in the one reply style, the sentence being said with a
 * soft tint and a 3 dp bar on its left. Only the marker moves; nothing changes size, weight or colour as it passes.
 * [liveText] ends with the sentence being said; everything before it is already said.
 */
@Composable
internal fun SayingReply(
    liveText: String,
    saying: SayingSentence,
) {
    val earlier = liveText.removeSuffix(saying.text).trim()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (earlier.isNotEmpty()) {
            Text(earlier, style = MayaTextStyle, color = MaterialTheme.colorScheme.onBackground)
        }
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline))
            Text(
                saying.text,
                style = MayaTextStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.background(TutorTheme.colors.pressedFill).padding(horizontal = Spacing.s),
            )
        }
    }
}
