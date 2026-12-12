package io.github.jithinspace.englishtutor.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Motion tokens from the token sheet. Everything is off when the user turns animations off. */
object Motion {
    /** cubic-bezier(.23, 1, .32, 1) */
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    const val ENTRANCE_MS = 260
    const val STAGGER_MS = 40
    const val ACCORDION_MS = 220
    const val PRESS_MS = 120
    const val PRESS_SCALE = 0.97f
    val entranceRise = 8.dp

    fun <T> entrance() = tween<T>(ENTRANCE_MS, easing = EaseOut)

    fun <T> accordion() = tween<T>(ACCORDION_MS, easing = EaseOut)

    fun <T> press() = tween<T>(PRESS_MS, easing = EaseOut)
}

/** True when the user asked for no animation (Remove animations, or animator scale 0). */
@Composable
fun rememberReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
