package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import io.github.jithinspace.englishtutor.ui.theme.Motion
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion
import kotlinx.coroutines.delay

/**
 * First-open entrance: opacity and an 8 dp rise over 260 ms, [index] x 40 ms apart, most important first.
 * Does nothing when the user turned animations off.
 */
@Composable
fun Modifier.entrance(index: Int): Modifier {
    if (rememberReduceMotion()) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index * Motion.STAGGER_MS.toLong())
        progress.animateTo(1f, Motion.entrance())
    }
    val risePx = with(LocalDensity.current) { Motion.entranceRise.toPx() }
    return this
        .alpha(progress.value)
        .graphicsLayer { translationY = (1f - progress.value) * risePx }
}
