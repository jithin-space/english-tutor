package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Values come from the design token sheet (docs/design-tokens.md, v3).
// One colour, one meaning: terracotta = act, blue = correction, green = streak and progress.
// Red is only for real errors and the live mic.

internal val LightColors =
    lightColorScheme(
        primary = Color(0xFFAE5129),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFEFEBE7),
        onPrimaryContainer = Color(0xFF211F1C),
        secondary = Color(0xFF67615B),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEFEBE7),
        onSecondaryContainer = Color(0xFF211F1C),
        tertiary = Color(0xFF2A5FA0),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE6EEF8),
        onTertiaryContainer = Color(0xFF2A5FA0),
        background = Color(0xFFF7F5F3),
        onBackground = Color(0xFF211F1C),
        surface = Color(0xFFF7F5F3),
        onSurface = Color(0xFF211F1C),
        surfaceVariant = Color(0xFFEFEBE7),
        onSurfaceVariant = Color(0xFF67615B),
        surfaceContainerLowest = Color(0xFFF7F5F3),
        surfaceContainerLow = Color(0xFFF7F5F3),
        surfaceContainer = Color(0xFFEFEBE7),
        surfaceContainerHigh = Color(0xFFEFEBE7),
        surfaceContainerHighest = Color(0xFFEFEBE7),
        outline = Color(0xFFDAD4CD),
        outlineVariant = Color(0xFFDAD4CD),
        error = Color(0xFFB3382C),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )

internal val DarkColors =
    darkColorScheme(
        primary = Color(0xFFF0A27A),
        onPrimary = Color(0xFF141416),
        primaryContainer = Color(0xFF1D1D21),
        onPrimaryContainer = Color(0xFFEDEBE8),
        secondary = Color(0xFFAAA6A2),
        onSecondary = Color(0xFF141416),
        secondaryContainer = Color(0xFF1D1D21),
        onSecondaryContainer = Color(0xFFEDEBE8),
        tertiary = Color(0xFF8DB8E8),
        onTertiary = Color(0xFF141416),
        tertiaryContainer = Color(0xFF1C2B3D),
        onTertiaryContainer = Color(0xFF8DB8E8),
        background = Color(0xFF141416),
        onBackground = Color(0xFFEDEBE8),
        surface = Color(0xFF141416),
        onSurface = Color(0xFFEDEBE8),
        surfaceVariant = Color(0xFF1D1D21),
        onSurfaceVariant = Color(0xFFAAA6A2),
        surfaceContainerLowest = Color(0xFF141416),
        surfaceContainerLow = Color(0xFF141416),
        surfaceContainer = Color(0xFF1D1D21),
        surfaceContainerHigh = Color(0xFF1D1D21),
        surfaceContainerHighest = Color(0xFF1D1D21),
        outline = Color(0xFF2C2C31),
        outlineVariant = Color(0xFF2C2C31),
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
)

internal val LightTutorColors =
    TutorColors(
        success = Color(0xFF216348),
        recording = Color(0xFFB3382C),
        micFill = Color(0xFFAE5129),
        onMicFill = Color(0xFFFFFFFF),
        disabled = Color(0xFFE6E1DA),
        primaryPressed = Color(0xFF9A4421),
        correctionBorder = Color(0xFFB9CDE6),
        barMuted = Color(0xFFCFC8BF),
        track = Color(0xFFE6E1DA),
    )

internal val DarkTutorColors =
    TutorColors(
        success = Color(0xFF7CD3A0),
        recording = Color(0xFFFFB4AB),
        micFill = Color(0xFFF0A27A),
        onMicFill = Color(0xFF141416),
        disabled = Color(0xFF2C2C31),
        primaryPressed = Color(0xFFF5B896),
        correctionBorder = Color(0xFF34506F),
        barMuted = Color(0xFF3A3A40),
        track = Color(0xFF2C2C31),
    )

internal val LocalTutorColors = staticCompositionLocalOf { LightTutorColors }
