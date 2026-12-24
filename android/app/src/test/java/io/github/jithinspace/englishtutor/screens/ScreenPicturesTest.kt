package io.github.jithinspace.englishtutor.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Saves pictures of the screens to `app/build/screens/` (CI uploads them as the `lilibo-screens` artifact), at 360 dp
 * wide, in dark and light, at 100% and 200% text. They are not compared with anything: a person looks at them.
 * Invented names only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1100dp-xxhdpi")
class ScreenPicturesTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shoot(
        name: String,
        dark: Boolean,
        fontScale: Float,
        content: @androidx.compose.runtime.Composable (Boolean) -> Unit,
    ) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) { content(dark) }
        }
        val mode = if (dark) "dark" else "light"
        val text = if (fontScale > 1f) "200" else "100"
        compose.onRoot().captureRoboImage("build/screens/$name-$mode-$text.png")
    }

    @Test
    fun choosersLight() = shoot("choosers", dark = false, fontScale = 1f) { ChooserScreen(it) }

    @Test
    fun choosersDark() = shoot("choosers", dark = true, fontScale = 1f) { ChooserScreen(it) }

    @Test
    fun choosersLarge() = shoot("choosers", dark = false, fontScale = 2f) { ChooserScreen(it) }

    @Test
    fun progressPiecesDark() = shoot("progress-pieces", dark = true, fontScale = 1f) { ProgressPieces(it) }

    @Test
    fun progressPiecesLarge() = shoot("progress-pieces", dark = false, fontScale = 2f) { ProgressPieces(it) }
}
