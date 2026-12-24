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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.SchibstedGrotesk

/**
 * The one look of every chooser (choosers spec v1): chosen = tick badge + 2 dp rose border + bold + tinted fill,
 * nothing chosen = neutral border and an empty badge, error = red border and a helper line with words. Change a
 * number here and every chooser in the app follows.
 */
internal object Chooser {
    const val BORDER_DP = 2
    const val DISABLED_ALPHA = 0.4f
    const val TINT_ALPHA = 0.15f
    const val PRESSED_ALPHA = 0.25f
    val TileRadius = 16.dp
    val TileMinHeight = 76.dp
    val RowMinHeight = 56.dp
    val ValueRowHeight = 64.dp
    val Badge = 24.dp
    val SquareBadgeRadius = 7.dp
    val TileIcon = 26.dp
    val TileGap = 10.dp
    val TouchTarget = 48.dp

    /** Text in choosers: 14 sp, 600 weight, 800 when chosen. */
    fun label(chosen: Boolean) =
        androidx.compose.ui.text.TextStyle(
            fontFamily = SchibstedGrotesk,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold,
        )

    /** Red for errors only: #FF8A80 on dark, #B3261E on light. */
    @Composable
    fun error(): Color =
        if (MaterialTheme.colorScheme.background.luminance() <
            0.5f
        ) {
            Color(0xFFFF8A80)
        } else {
            Color(0xFFB3261E)
        }

    @Composable
    fun tint(alpha: Float): Color =
        MaterialTheme.colorScheme.primary
            .copy(alpha = alpha)
            .compositeOver(MaterialTheme.colorScheme.background)

    /** The border colour of a chooser: red on error, rose when chosen, neutral otherwise. */
    @Composable
    fun border(
        chosen: Boolean,
        error: Boolean,
    ): Color =
        when {
            chosen -> MaterialTheme.colorScheme.primary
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

/** The 24 dp badge: round to pick one, square to pick several; an empty outline until chosen, then rose with a tick. */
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
        Surface(shape = shape, color = scheme.primary, modifier = base) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    } else {
        Box(modifier = base.border(1.5.dp, if (error) Chooser.error() else scheme.outline, shape))
    }
}

/** A small gap helper so callers do not repeat the tile spacing. */
internal fun Modifier.chooserPadding(): Modifier = padding(horizontal = 12.dp, vertical = 10.dp)
