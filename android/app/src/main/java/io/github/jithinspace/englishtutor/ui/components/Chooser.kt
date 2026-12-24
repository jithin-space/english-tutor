package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.SchibstedGrotesk
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme

/**
 * The one look of every chooser (choosers spec v1, tokens v5): chosen = tick badge + 2 dp neutral edge + bold + a
 * neutral lifted fill (no rose), nothing chosen = neutral border and an empty badge, error = red border and a helper
 * line with words. Change a number here and every chooser in the app follows.
 */
internal object Chooser {
    const val BORDER_DP = 2
    const val DISABLED_ALPHA = 0.4f
    val TileRadius = 16.dp
    val TileMinHeight = 76.dp
    val RowMinHeight = 56.dp
    val ValueRowHeight = 64.dp
    val Badge = 24.dp
    val SquareBadgeRadius = 7.dp
    val TileIcon = 26.dp
    val TileGap = 12.dp
    val TouchTarget = 48.dp

    /** Text in choosers: 14 sp, 600 weight, 800 when chosen. */
    fun label(chosen: Boolean) =
        androidx.compose.ui.text.TextStyle(
            fontFamily = SchibstedGrotesk,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold,
        )

    /** Red for errors only (token `error`). */
    @Composable
    fun error(): Color = MaterialTheme.colorScheme.error

    /** The fill of a tile or row: the pressed fill, the chosen fill, or the plain background. */
    @Composable
    fun fill(
        pressed: Boolean,
        chosen: Boolean,
    ): Color =
        when {
            pressed -> TutorTheme.colors.pressedFill
            chosen -> TutorTheme.colors.chosenFill
            else -> MaterialTheme.colorScheme.background
        }

    /** The border colour of a chooser: the chosen edge, red on error, the outline otherwise. */
    @Composable
    fun border(
        chosen: Boolean,
        error: Boolean,
    ): Color =
        when {
            chosen -> TutorTheme.colors.chosenEdge
            error -> error()
            else -> MaterialTheme.colorScheme.outline
        }
}

/** The line under a chooser: what to do ("Choose one"), or, with [error], why Continue waits (red, with an icon). */
@Composable
fun ChooserHelper(
    text: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.semantics { if (error) liveRegion = LiveRegionMode.Polite },
    ) {
        if (error) {
            Icon(
                painterResource(R.drawable.ic_info),
                contentDescription = null,
                tint = Chooser.error(),
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text,
            style = Chooser.label(chosen = error).copy(fontSize = 13.sp, lineHeight = 17.sp),
            color = if (error) Chooser.error() else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The 24 dp badge: round to pick one, square to pick several; empty until chosen, then neutral with a tick. */
@Composable
internal fun ChooserBadge(
    chosen: Boolean,
    multiple: Boolean,
    error: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = if (multiple) RoundedCornerShape(Chooser.SquareBadgeRadius) else CircleShape
    val base = modifier.size(Chooser.Badge)
    if (chosen) {
        Surface(shape = shape, color = TutorTheme.colors.chosenEdge, modifier = base) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = scheme.background,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    } else {
        Box(modifier = base.border(1.5.dp, if (error) Chooser.error() else scheme.outline, shape))
    }
}

/** A small gap helper so callers do not repeat the tile spacing. */
internal fun Modifier.chooserPadding(): Modifier = padding(horizontal = 12.dp, vertical = 12.dp)
