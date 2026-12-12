package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** Fixed light and dark colour schemes: dynamic colour is off so the app looks the same on every phone. */
@Composable
fun EnglishTutorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalTutorColors provides if (darkTheme) DarkTutorColors else LightTutorColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = TutorTypography,
            shapes = TutorShapes,
            content = content,
        )
    }
}

/** Colour roles that are not part of the Material scheme. */
object TutorTheme {
    val colors: TutorColors
        @Composable get() = LocalTutorColors.current
}
