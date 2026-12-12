package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Values come from the design token sheet (design/design-tokens.md, v1).
// Amber (tertiary) means "learn", not "error". Red is only for the live mic and real errors.

internal val LightColors =
    lightColorScheme(
        primary = Color(0xFF1F5C7A),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD3E8F2),
        onPrimaryContainer = Color(0xFF123F55),
        secondary = Color(0xFF4A5866),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE9EEF3),
        onSecondaryContainer = Color(0xFF14202B),
        tertiary = Color(0xFF8A5A00),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFF3D6),
        onTertiaryContainer = Color(0xFF4D3A14),
        background = Color(0xFFF5F7FA),
        onBackground = Color(0xFF14202B),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF14202B),
        surfaceVariant = Color(0xFFE9EEF3),
        onSurfaceVariant = Color(0xFF4A5866),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFFFFF),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFE9EEF3),
        surfaceContainerHighest = Color(0xFFE9EEF3),
        outline = Color(0xFFDDE4EA),
        outlineVariant = Color(0xFFDDE4EA),
        error = Color(0xFFB3382C),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )

internal val DarkColors =
    darkColorScheme(
        primary = Color(0xFF8CC8E0),
        onPrimary = Color(0xFF0F171C),
        primaryContainer = Color(0xFF1F3A4A),
        onPrimaryContainer = Color(0xFFBFE3F2),
        secondary = Color(0xFFA9B7C3),
        onSecondary = Color(0xFF0F171C),
        secondaryContainer = Color(0xFF1E2B33),
        onSecondaryContainer = Color(0xFFE6EDF2),
        tertiary = Color(0xFFF0C877),
        onTertiary = Color(0xFF3A2D12),
        tertiaryContainer = Color(0xFF3A2D12),
        onTertiaryContainer = Color(0xFFE3CFA0),
        background = Color(0xFF0F171C),
        onBackground = Color(0xFFE6EDF2),
        surface = Color(0xFF172228),
        onSurface = Color(0xFFE6EDF2),
        surfaceVariant = Color(0xFF1E2B33),
        onSurfaceVariant = Color(0xFFA9B7C3),
        surfaceContainerLowest = Color(0xFF0F171C),
        surfaceContainerLow = Color(0xFF172228),
        surfaceContainer = Color(0xFF172228),
        surfaceContainerHigh = Color(0xFF1E2B33),
        surfaceContainerHighest = Color(0xFF1E2B33),
        outline = Color(0xFF2A3842),
        outlineVariant = Color(0xFF2A3842),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690003),
        errorContainer = Color(0xFF5C1A14),
        onErrorContainer = Color(0xFFFFDAD6),
    )

/** Roles the Material scheme has no slot for. */
@Immutable
data class TutorColors(
    val success: Color,
    /** The live microphone only. */
    val recording: Color,
    val micFill: Color,
    val onMicFill: Color,
    val disabled: Color,
)

internal val LightTutorColors =
    TutorColors(
        success = Color(0xFF2E7D4F),
        recording = Color(0xFFB3382C),
        micFill = Color(0xFF1F5C7A),
        onMicFill = Color(0xFFFFFFFF),
        disabled = Color(0xFFC5CFD8),
    )

internal val DarkTutorColors =
    TutorColors(
        success = Color(0xFF7CD3A0),
        recording = Color(0xFFFFB4AB),
        micFill = Color(0xFF2A7396),
        onMicFill = Color(0xFFFFFFFF),
        disabled = Color(0xFF2A3842),
    )

internal val LocalTutorColors = staticCompositionLocalOf { LightTutorColors }
