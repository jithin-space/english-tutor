package io.github.jithinspace.englishtutor.ui.components

import kotlin.random.Random

/** The mouth patches laid on Lily's photo. */
enum class LilyMouth { Closed, Half, Ah, Oo, Ee }

/** The eye patches laid on Lily's photo; [Open] is the photo itself. */
enum class LilyEyes { Open, Half, Closed }

internal object LilyFaceMotion {
    const val QUIET = 0.08f
    const val SOFT = 0.25f
    const val MIN_HOLD_MS = 80L
    const val OO_EVERY_MS = 1_200L
    const val OO_HOLD_MS = 160L
    const val SENTENCE_END_MIN_MS = 1_000L
    const val EE_HOLD_MS = 400L
    const val BLINK_MIN_MS = 3_000L
    const val BLINK_MAX_MS = 5_000L
}

/** One blink: half, closed, half, then open again. Durations in milliseconds. */
internal val BlinkFrames: List<Pair<LilyEyes, Long>> =
    listOf(LilyEyes.Half to 50L, LilyEyes.Closed to 70L, LilyEyes.Half to 70L)

/** How long to wait before the next blink, in milliseconds (3 to 5 s, so two blinks are never within 2 s). */
internal fun nextBlinkDelay(random: Random = Random.Default): Long =
    random.nextLong(LilyFaceMotion.BLINK_MIN_MS, LilyFaceMotion.BLINK_MAX_MS + 1)

/** The mouth for a plain loudness [level] (0 to 1): closed, half open, or open. */
internal fun mouthFor(level: Float): LilyMouth =
    when {
        level < LilyFaceMotion.QUIET -> LilyMouth.Closed
        level < LilyFaceMotion.SOFT -> LilyMouth.Half
        else -> LilyMouth.Ah
    }

/**
 * Chooses the mouth while Lily speaks, from her audio loudness. Loudness gives closed, half or open; the shape changes
 * at most every 80 ms; "oo" shows briefly about every 1.2 s of speech; "ee" (a smile) shows for 400 ms when a stretch
 * of speech of a second or more ends. This is approximate lip movement, not true lip-sync.
 */
internal class MouthTracker {
    private var shown = LilyMouth.Closed
    private var changedAt = 0L
    private var speechMs = 0L
    private var lastAt = -1L
    private var nextOoAt = LilyFaceMotion.OO_EVERY_MS
    private var specialUntil = 0L
    private var special = LilyMouth.Closed

    fun update(
        nowMs: Long,
        level: Float,
    ): LilyMouth {
        val step = if (lastAt < 0) 0L else nowMs - lastAt
        lastAt = nowMs
        val talking = level >= LilyFaceMotion.QUIET
        if (talking) {
            speechMs += step
            if (speechMs >= nextOoAt) {
                nextOoAt += LilyFaceMotion.OO_EVERY_MS
                hold(LilyMouth.Oo, nowMs, LilyFaceMotion.OO_HOLD_MS)
            }
        } else if (speechMs >= LilyFaceMotion.SENTENCE_END_MIN_MS) {
            hold(LilyMouth.Ee, nowMs, LilyFaceMotion.EE_HOLD_MS)
            speechMs = 0
            nextOoAt = LilyFaceMotion.OO_EVERY_MS
        } else if (!talking && nowMs >= specialUntil) {
            speechMs = 0
            nextOoAt = LilyFaceMotion.OO_EVERY_MS
        }
        val wanted = if (nowMs < specialUntil) special else mouthFor(level)
        if (wanted != shown && nowMs - changedAt >= LilyFaceMotion.MIN_HOLD_MS) {
            shown = wanted
            changedAt = nowMs
        }
        return shown
    }

    private fun hold(
        mouth: LilyMouth,
        nowMs: Long,
        forMs: Long,
    ) {
        special = mouth
        specialUntil = nowMs + forMs
    }

    fun reset() {
        shown = LilyMouth.Closed
        speechMs = 0
        lastAt = -1
        nextOoAt = LilyFaceMotion.OO_EVERY_MS
        specialUntil = 0
    }
}
