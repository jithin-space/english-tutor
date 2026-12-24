package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/** Checks the design tokens against the contrast rules: 4.5:1 for text, 3:1 for large text and icons. */
class ContrastTest {
    private fun channel(value: Int): Double {
        val c = value / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(color: Color): Double {
        val argb = color.toArgb()
        return 0.2126 * channel((argb shr 16) and 0xFF) +
            0.7152 * channel((argb shr 8) and 0xFF) +
            0.0722 * channel(argb and 0xFF)
    }

    private fun ratio(
        a: Color,
        b: Color,
    ): Double {
        val (high, low) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (high + 0.05) / (low + 0.05)
    }

    private fun check(
        name: String,
        foreground: Color,
        background: Color,
        minimum: Double,
    ) {
        val actual = ratio(foreground, background)
        assertTrue("$name: contrast %.2f is below %.1f".format(actual, minimum), actual >= minimum)
    }

    private fun checkScheme(
        label: String,
        colors: ColorScheme,
        extra: TutorColors,
    ) {
        check("$label text on background", colors.onBackground, colors.background, TEXT)
        check("$label text on surface", colors.onSurface, colors.surface, TEXT)
        check("$label secondary text on background", colors.onSurfaceVariant, colors.background, TEXT)
        check("$label secondary text on surface", colors.onSurfaceVariant, colors.surface, TEXT)
        check("$label on primary", colors.onPrimary, colors.primary, TEXT)
        check("$label primary on background", colors.primary, colors.background, TEXT)
        check("$label learner bubble", colors.onPrimaryContainer, colors.primaryContainer, TEXT)
        check("$label error text", colors.onErrorContainer, colors.errorContainer, TEXT)
        check("$label success on background", extra.success, colors.background, TEXT)
        check("$label recording on background", extra.recording, colors.background, LARGE)
        check("$label mic label", extra.onMicFill, extra.micFill, TEXT)
        check("$label mic label while recording", colors.background, extra.recording, TEXT)
        check("$label secondary text on fields", colors.onSurfaceVariant, colors.surfaceVariant, TEXT)
        check("$label white on pressed CTA", colors.onPrimary, extra.primaryPressed, LARGE)
        check("$label chosen edge on background", extra.chosenEdge, colors.background, LARGE)
        check("$label text on chosen fill", colors.onBackground, extra.chosenFill, TEXT)
        check("$label text on pressed fill", colors.onBackground, extra.pressedFill, TEXT)
        check("$label error on background", colors.error, colors.background, TEXT)
        check("$label older chart bars", extra.barMuted, colors.background, LARGE)
        check("$label control edge on background", colors.outline, colors.background, LARGE)
        check("$label control edge on surface", colors.outline, colors.surface, LARGE)
        check("$label accent on fields", colors.primary, colors.surfaceVariant, LARGE)
        check("$label mic label while disabled", colors.onSurfaceVariant, extra.disabled, TEXT)
    }

    @Test
    fun `light theme meets contrast rules`() = checkScheme("light", LightColors, LightTutorColors)

    @Test
    fun `dark theme meets contrast rules`() = checkScheme("dark", DarkColors, DarkTutorColors)

    private companion object {
        const val TEXT = 4.5
        const val LARGE = 3.0
    }
}
