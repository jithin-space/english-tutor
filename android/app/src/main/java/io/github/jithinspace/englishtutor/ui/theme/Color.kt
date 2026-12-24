package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Values come from the design token sheet (docs/design-tokens.md, v5, palette B: softer rose, used less).
// Neutral surfaces and text. Rose is only the one main action of a screen; links, tabs, ticks and chosen borders are
// neutral. Green only for done or fixed, red only for errors. No blue and no tinted fills.
// Material "outline" is the control edge (3:1); hairline dividers use "outlineVariant".

/**
 * The one place the accent colour is defined (Jithin chose rose, softer on dark). Every other colour is a neutral
 * token below. To try another accent, change only this object (and re-run ContrastTest).
 */
internal object Accent {
    // Rose (tokens v5). Contrast on the page background: 6.75 light, 6.0 dark.
    val light = Color(0xFFA3214F)
    val dark = Color(0xFFD67498)

    /** Text and icons on a filled accent area. */
    val onLight = Color(0xFFFFFFFF)
    val onDark = Color(0xFF17110F)

    /** Filled accent while pressed. */
    val pressedLight = Color(0xFF8A1A42)
    val pressedDark = Color(0xFFE08CAA)
}

private val PaperLight = Color(0xFFFAF6F0)
private val SurfaceLight = Color(0xFFEFE9DF)
private val DividerLight = Color(0xFFDDD6CB)
private val InkLight = Color(0xFF1B1A18)
private val InkSoftLight = Color(0xFF665F58)
private val PaperDark = Color(0xFF151312)
private val SurfaceDark = Color(0xFF1F1C1A)
private val DividerDark = Color(0xFF302B28)
private val InkDark = Color(0xFFF1EDE7)
private val InkSoftDark = Color(0xFFB0AAA3)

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
        tertiary = InkLight,
        onTertiary = PaperLight,
        tertiaryContainer = SurfaceLight,
        onTertiaryContainer = InkLight,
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
        outline = Color(0xFF857D74),
        outlineVariant = DividerLight,
        error = Color(0xFFC5221F),
        onError = Color(0xFFFFFFFF),
        errorContainer = SurfaceLight,
        onErrorContainer = InkLight,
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
        tertiary = InkDark,
        onTertiary = PaperDark,
        tertiaryContainer = SurfaceDark,
        onTertiaryContainer = InkDark,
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
        outline = Color(0xFF8F8880),
        outlineVariant = DividerDark,
        error = Color(0xFFF4504E),
        onError = Color(0xFF17110F),
        errorContainer = SurfaceDark,
        onErrorContainer = InkDark,
    )

/** Roles the Material scheme has no slot for. */
@Immutable
data class TutorColors(
    /** Streak, wins and an improving trend. */
    val success: Color,
    /** The live microphone only (the error red). */
    val recording: Color,
    val micFill: Color,
    val onMicFill: Color,
    val disabled: Color,
    /** CTA pressed or hovered. */
    val primaryPressed: Color,
    /** Chart bars. */
    val barMuted: Color,
    /** Chart and progress tracks. */
    val track: Color,
    /** Fill of a chosen chooser: a neutral lift, never tinted. */
    val chosenFill: Color,
    /** Fill of a chooser while pressed: one step stronger than [chosenFill]. */
    val pressedFill: Color,
    /** The 2 dp edge of a chosen chooser. */
    val chosenEdge: Color,
)

internal val LightTutorColors =
    TutorColors(
        success = Color(0xFF216348),
        recording = Color(0xFFC5221F),
        micFill = Accent.light,
        onMicFill = Accent.onLight,
        disabled = Color(0xFFE1DEDA),
        primaryPressed = Accent.pressedLight,
        barMuted = Color(0xFF948C82),
        track = SurfaceLight,
        chosenFill = Color(0xFFE6DFD3),
        pressedFill = Color(0xFFDCD3C5),
        chosenEdge = InkLight,
    )

internal val DarkTutorColors =
    TutorColors(
        success = Color(0xFF7CD3A0),
        recording = Color(0xFFF4504E),
        micFill = Accent.dark,
        onMicFill = Accent.onDark,
        disabled = DividerDark,
        primaryPressed = Accent.pressedDark,
        barMuted = Color(0xFF6B655F),
        track = SurfaceDark,
        chosenFill = Color(0xFF272220),
        pressedFill = Color(0xFF322C29),
        chosenEdge = Color(0xFFD9D4CD),
    )

internal val LocalTutorColors = staticCompositionLocalOf { LightTutorColors }
