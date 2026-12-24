package io.github.jithinspace.englishtutor.ui.settings

/**
 * Counts quick taps on one thing, like the version number: [tap] is true on the [required]th tap when each tap came
 * within [windowMillis] of the one before. A pause starts the count again, so a few idle taps never add up.
 */
class TapCounter(
    private val required: Int = REQUIRED_TAPS,
    private val windowMillis: Long = WINDOW_MILLIS,
) {
    private var count = 0
    private var lastTap = 0L

    /** Taps still needed to reach [required], counting from the last tap. */
    val tapsLeft: Int get() = required - count

    fun tap(nowMillis: Long): Boolean {
        count = if (count > 0 && nowMillis - lastTap <= windowMillis) count + 1 else 1
        lastTap = nowMillis
        if (count < required) return false
        count = 0
        return true
    }

    companion object {
        const val REQUIRED_TAPS = 7
        const val WINDOW_MILLIS = 2_000L
    }
}
