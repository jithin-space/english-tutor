package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Side petal angles in degrees from upright, and the motion timings, from the petals motion note (Arjun). */
internal object PetalMotion {
    const val IDLE = 32f
    const val IDLE_DRIFT = 2f
    const val THINKING = 12f
    const val LISTEN_BASE = 36f
    const val LISTEN_RANGE = 10f
    const val SPEAK_CLOSED = 5f
    const val SPEAK_OPEN = 21f

    /** Reduced motion: one fixed pose per state. */
    const val REDUCED_LISTENING = 40f
    const val REDUCED_SPEAKING = 14f

    const val BREATH_HALF_MS = 2_000
    const val SETTLE_MS = 250
    const val CROSSFADE_MS = 150
    const val ATTACK_MS = 60
    const val RELEASE_MS = 220
    const val SPEAK_HALF_MS = 700
}

/** What the petals do right now: the angle of the side petals, and how much of the bud (not the mic) shows. */
internal class PetalPose(
    val angle: Animatable<Float, *>,
    val bud: Animatable<Float, *>,
)

/** The pose that goes with a state when nothing moves (reduced motion), or where a state's motion starts. */
internal fun restingAngle(state: OrbState): Float =
    when (state) {
        OrbState.Idle -> PetalMotion.IDLE
        OrbState.Listening -> PetalMotion.REDUCED_LISTENING
        OrbState.Thinking -> PetalMotion.THINKING
        OrbState.Speaking -> PetalMotion.REDUCED_SPEAKING
    }

/** The angle of the side petals for a mic [level] from 0 to 1 while the learner talks: 36 to 46 degrees. */
internal fun listeningAngle(level: Float): Float =
    PetalMotion.LISTEN_BASE + PetalMotion.LISTEN_RANGE * level.coerceIn(0f, 1f)

/**
 * Drives the petals for [state]. Idle: they breathe (32 to 30 degrees over 4 s). Listening: they follow the mic
 * [level] (quick to open, slower to close). Thinking: they close to 12 degrees. Speaking: the mic crossfades to a bud
 * that opens and closes slowly. With reduced motion every state is one fixed pose and the swap is instant.
 *
 * Lily's own audio level is not available to the app, so the speaking bud pulses on a calm fixed rhythm instead of
 * following her voice.
 */
@Composable
internal fun rememberPetalPose(
    state: OrbState,
    level: State<Float>?,
    reduceMotion: Boolean,
): PetalPose {
    val angle = remember { Animatable(PetalMotion.IDLE) }
    val bud = remember { Animatable(0f) }
    LaunchedEffect(state, reduceMotion) {
        val crossfade: FiniteAnimationSpec<Float> =
            if (reduceMotion) snap() else tween(PetalMotion.CROSSFADE_MS)
        launch { bud.animateTo(if (state == OrbState.Speaking) 1f else 0f, crossfade) }
        if (reduceMotion) {
            angle.snapTo(restingAngle(state))
            return@LaunchedEffect
        }
        when (state) {
            OrbState.Listening -> followLevel(angle, level)
            OrbState.Speaking -> pulse(angle)
            OrbState.Thinking -> angle.animateTo(PetalMotion.THINKING, settle())
            OrbState.Idle -> breathe(angle)
        }
    }
    return remember(angle, bud) { PetalPose(angle, bud) }
}

private fun settle() = tween<Float>(PetalMotion.SETTLE_MS, easing = FastOutSlowInEasing)

private suspend fun followLevel(
    angle: Animatable<Float, *>,
    level: State<Float>?,
) {
    snapshotFlow { level?.value ?: 0f }.collectLatest { value ->
        val target = listeningAngle(value)
        val ms = if (target > angle.value) PetalMotion.ATTACK_MS else PetalMotion.RELEASE_MS
        angle.animateTo(target, tween<Float>(ms))
    }
}

private suspend fun breathe(angle: Animatable<Float, *>) {
    angle.animateTo(PetalMotion.IDLE, settle())
    val half = tween<Float>(PetalMotion.BREATH_HALF_MS, easing = FastOutSlowInEasing)
    while (true) {
        angle.animateTo(PetalMotion.IDLE - PetalMotion.IDLE_DRIFT, half)
        angle.animateTo(PetalMotion.IDLE, half)
    }
}

private suspend fun pulse(angle: Animatable<Float, *>) {
    val half = tween<Float>(PetalMotion.SPEAK_HALF_MS, easing = FastOutSlowInEasing)
    while (true) {
        angle.animateTo(PetalMotion.SPEAK_OPEN, half)
        angle.animateTo(PetalMotion.SPEAK_CLOSED, half)
    }
}
