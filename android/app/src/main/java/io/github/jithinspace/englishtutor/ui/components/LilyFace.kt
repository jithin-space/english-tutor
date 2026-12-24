package io.github.jithinspace.englishtutor.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@DrawableRes
private fun LilyMouth.picture(): Int =
    when (this) {
        LilyMouth.Neutral -> R.drawable.lily_neutral
        LilyMouth.Oo -> R.drawable.lily_mouth_oo
        LilyMouth.Ah -> R.drawable.lily_mouth_ah
        LilyMouth.Ee -> R.drawable.lily_mouth_ee
        LilyMouth.EyesClosed -> R.drawable.lily_eyes_closed
    }

/**
 * Lily's face in a circle. Still by default. With [speaking] true and a [level] (her audio loudness, 0 to 1) the mouth
 * follows the sound; she blinks now and then. When the phone's reduce-motion setting is on, only the still picture is
 * shown. Decorative: TalkBack skips it, the tutor's name is read elsewhere.
 */
@Composable
fun LilyFace(
    size: Dp,
    modifier: Modifier = Modifier,
    speaking: Boolean = false,
    level: State<Float>? = null,
    animate: Boolean = true,
) {
    val reduceMotion = rememberReduceMotion()
    val moving = animate && !reduceMotion
    val picture = if (moving) rememberLilyPicture(speaking, level) else LilyMouth.Neutral
    Image(
        painter = painterResource(picture.picture()),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.size(size).clip(CircleShape).clearAndSetSemantics {},
    )
}

@Composable
private fun rememberLilyPicture(
    speaking: Boolean,
    level: State<Float>?,
): LilyMouth {
    var blinking by remember { mutableStateOf(false) }
    var beat by remember { mutableIntStateOf(0) }
    var mouth by remember { mutableStateOf(LilyMouth.Neutral) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(nextBlinkDelay())
            blinking = true
            delay(LilyFaceMotion.BLINK_HOLD_MS)
            blinking = false
        }
    }
    LaunchedEffect(speaking, level) {
        if (!speaking) {
            mouth = LilyMouth.Neutral
            return@LaunchedEffect
        }
        snapshotFlow { level?.value ?: 0f }.collectLatest { value ->
            beat += 1
            mouth = mouthFor(value, beat)
        }
    }
    return if (blinking && mouth == LilyMouth.Neutral) LilyMouth.EyesClosed else mouth
}
