package io.github.jithinspace.englishtutor.ui.components

import kotlin.random.Random

/** The pictures of Lily's face. Each is the same portrait with one change, so swapping them never moves her. */
enum class LilyMouth { Neutral, Oo, Ah, Ee, EyesClosed }

internal object LilyFaceMotion {
    /** Below this loudness (0 to 1) the mouth rests. */
    const val QUIET = 0.06f
    const val SOFT = 0.22f
    const val LOUD = 0.5f
    const val BLINK_MIN_MS = 2_500L
    const val BLINK_MAX_MS = 5_500L
    const val BLINK_HOLD_MS = 140L
}

/**
 * The picture for Lily's audio [level] (0 to 1). Quiet: resting mouth. Soft: rounded "oo". Medium: wide "ee" on every
 * other beat so the mouth does not repeat. Loud: open "ah". [beat] is a counter that grows while she speaks.
 */
internal fun mouthFor(
    level: Float,
    beat: Int,
): LilyMouth =
    when {
        level < LilyFaceMotion.QUIET -> LilyMouth.Neutral
        level < LilyFaceMotion.SOFT -> LilyMouth.Oo
        level < LilyFaceMotion.LOUD -> if (beat % 2 == 0) LilyMouth.Ee else LilyMouth.Ah
        else -> LilyMouth.Ah
    }

/** How long to wait before the next blink, in milliseconds. */
internal fun nextBlinkDelay(random: Random = Random.Default): Long =
    random.nextLong(LilyFaceMotion.BLINK_MIN_MS, LilyFaceMotion.BLINK_MAX_MS + 1)
