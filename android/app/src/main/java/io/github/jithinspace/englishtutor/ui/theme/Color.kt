package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Values come from the design token sheet (docs/design-tokens.md, v4, the Lilibo look).
// One colour, one meaning: accent = act and voice, blue = correction, green = progress.
// Red is only for real errors and the live mic.
// Material "outline" is the control edge (3:1); hairline dividers use "outlineVariant".

/**
 * The one place the accent colour is defined. Jithin is still choosing between rose, deep green and plum, so every
 * other colour in the app is derived from here or from the neutral tokens. To try another accent, change only this
 * object (and re-run ContrastTest).
 */
internal object Accent {
    // Rose (design-tokens v4 draft). Contrast on the page background: 6.6 light, 5.3 dark.
    val light = Color(0xFFA3214F)
    val dark = Color(0xFFE5568F)

    /** Text and icons on a filled accent area. */
    val onLight = Color(0xFFFFFFFF)
    val onDark = Color(0xFF121615)

    /** Filled accent while pressed. */
    val pressedLight = Color(0xFF8A1A42)
    val pressedDark = Color(0xFFF07FAA)

    /** Highlight to shadow ramp for the talk button (stops at 0, 0.3, 0.72 and 1). */
    val rampLight = listOf(Color(0xFFF6CFDC), Color(0xFFDC6C97), light, Color(0xFF5E1030))
    val rampDark = listOf(Color(0xFFF8CCDD), dark, Color(0xFFB83A6C), Color(0xFF6B1D3C))
}

private val PaperLight = Color(0xFFF4F3F0)
private val SurfaceLight = Color(0xFFE9E7E3)
private val DividerLight = Color(0xFFD9D6D1)
private val InkLight = Color(0xFF17191A)
private val InkSoftLight = Color(0xFF55595B)
private val PaperDark = Color(0xFF121615)
private val SurfaceDark = Color(0xFF1D2321)
private val DividerDark = Color(0xFF2A312F)
private val InkDark = Color(0xFFECEFED)
private val InkSoftDark = Color(0xFFA9B2AE)

internal val LightColors =
    lightColorScheme(
        primary = Accent.light,
        onPrimary = Accent.onLight,
        primaryContainer = SurfaceLight,
        onPrimaryContainer = InkLight,
        secondary = InkSoftLight,
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = SurfaceLight,
        onSecondaryContainer = InkLight,
        tertiary = Color(0xFF2A5FA0),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFDDE8F7),
        onTertiaryContainer = Color(0xFF2A5FA0),
        background = PaperLight,
        onBackground = InkLight,
        surface = PaperLight,
        onSurface = InkLight,
        surfaceVariant = SurfaceLight,
        onSurfaceVariant = InkSoftLight,
        surfaceContainerLowest = PaperLight,
        surfaceContainerLow = PaperLight,
        surfaceContainer = SurfaceLight,
        surfaceContainerHigh = SurfaceLight,
        surfaceContainerHighest = SurfaceLight,
        outline = Color(0xFF807C77),
        outlineVariant = DividerLight,
        error = Color(0xFFB3382C),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )

internal val DarkColors =
    darkColorScheme(
        primary = Accent.dark,
        onPrimary = Accent.onDark,
        primaryContainer = SurfaceDark,
        onPrimaryContainer = InkDark,
        secondary = InkSoftDark,
        onSecondary = PaperDark,
        secondaryContainer = SurfaceDark,
        onSecondaryContainer = InkDark,
        tertiary = Color(0xFF8DB8E8),
        onTertiary = PaperDark,
        tertiaryContainer = Color(0xFF1C2B3D),
        onTertiaryContainer = Color(0xFF8DB8E8),
        background = PaperDark,
        onBackground = InkDark,
        surface = PaperDark,
        onSurface = InkDark,
        surfaceVariant = SurfaceDark,
        onSurfaceVariant = InkSoftDark,
        surfaceContainerLowest = PaperDark,
        surfaceContainerLow = PaperDark,
        surfaceContainer = SurfaceDark,
        surfaceContainerHigh = SurfaceDark,
        surfaceContainerHighest = SurfaceDark,
        outline = Color(0xFF86918C),
        outlineVariant = DividerDark,
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690003),
        errorContainer = Color(0xFF5C1A14),
        onErrorContainer = Color(0xFFFFDAD6),
    )

/** Roles the Material scheme has no slot for. */
@Immutable
data class TutorColors(
    /** Streak, wins and an improving trend. */
    val success: Color,
    /** The live microphone only. */
    val recording: Color,
    val micFill: Color,
    val onMicFill: Color,
    val disabled: Color,
    /** CTA pressed or hovered. */
    val primaryPressed: Color,
    /** Border of the correction note. */
    val correctionBorder: Color,
    /** Chart bars. */
    val barMuted: Color,
    /** Chart and progress tracks. */
    val track: Color,
    /** Talk-button gradient stops at 0, 0.3, 0.72 and 1. */
    val orbRamp: List<Color>,
)

internal val LightTutorColors =
    TutorColors(
        success = Color(0xFF216348),
        recording = Color(0xFFB3382C),
        micFill = Accent.light,
        onMicFill = Accent.onLight,
        disabled = Color(0xFFE1DEDA),
        primaryPressed = Accent.pressedLight,
        correctionBorder = Color(0xFFB9CDE6),
        barMuted = Color(0xFFC9C5BF),
        track = SurfaceLight,
        orbRamp = Accent.rampLight,
    )

internal val DarkTutorColors =
    TutorColors(
        success = Color(0xFF7CD3A0),
        recording = Color(0xFFFFB4AB),
        micFill = Accent.dark,
        onMicFill = Accent.onDark,
        disabled = DividerDark,
        primaryPressed = Accent.pressedDark,
        correctionBorder = Color(0xFF34506F),
        barMuted = Color(0xFF3A4440),
        track = SurfaceDark,
        orbRamp = Accent.rampDark,
    )

internal val LocalTutorColors = staticCompositionLocalOf { LightTutorColors }
