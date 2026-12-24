package io.github.jithinspace.englishtutor.ui.conversation

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.components.LilyMouth

private const val LARGE_TEXT = 1.3f
private const val SHORT_SCREEN_DP = 600
private const val TOO_SHORT_DP = 480
private val STRIP = 88.dp
private val STRIP_SMALL = 56.dp
private val FACE = 72.dp
private val FACE_SMALL = 48.dp

/**
 * A fixed strip under the top bar with Lily's face, the same size in every state (a thicker ring while she speaks).
 * The conversation starts below it, so nothing is covered and nothing moves. A short screen (under 600 dp high) or
 * text above 1.3x gets a smaller strip; landscape and very short screens hide it.
 */
@Composable
internal fun LilyStrip(
    speaking: Boolean,
    level: State<Float>,
    saying: SayingSentence? = null,
    position: State<Int>? = null,
) {
    val configuration = LocalConfiguration.current
    if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        configuration.screenHeightDp < TOO_SHORT_DP
    ) {
        return
    }
    val small = configuration.screenHeightDp < SHORT_SCREEN_DP || configuration.fontScale > LARGE_TEXT
    Box(
        modifier = Modifier.fillMaxWidth().height(if (small) STRIP_SMALL else STRIP),
        contentAlignment = Alignment.Center,
    ) {
        val mouth = rememberWordMouth(saying, position)
        LilyFace(if (small) FACE_SMALL else FACE, speaking = speaking, level = level, wordMouth = mouth)
    }
}

/** The mouth from the word times of the sentence being said; null (so the loudness takes over) without them. */
@Composable
private fun rememberWordMouth(
    saying: SayingSentence?,
    position: State<Int>?,
): State<LilyMouth?> =
    remember(saying, position) {
        derivedStateOf { if (saying != null && position != null) wordMouth(saying, position.value) else null }
    }
