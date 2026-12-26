package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion

/** The size and stroke of the one loader used everywhere (design: 28 dp, 3 dp, one turn a second). */
private val LoaderSize = 28.dp
private val LoaderStroke = 3.dp
private const val TURN_MS = 1000
private const val ARC_DEGREES = 90f

/** Space between the loader and its words: beside it 12 dp, under it 16 dp. */
private val InlineGap = 12.dp
private val PageGap = 16.dp

/**
 * The one loader: a grey ring with a quarter arc turning on it, never rose. With "reduce motion" the arc stands
 * still. It always comes with a line of words ([LoadingLine], [LoadingPage]); on its own it says nothing to TalkBack.
 */
@Composable
fun Loader(modifier: Modifier = Modifier) {
    val still = rememberReduceMotion()
    val turn =
        if (still) {
            0f
        } else {
            rememberInfiniteTransition(label = "loader")
                .animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(TURN_MS, easing = LinearEasing), RepeatMode.Restart),
                    label = "turn",
                ).value
        }
    val track = MaterialTheme.colorScheme.outline
    val arc = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.size(LoaderSize)) {
        val stroke = LoaderStroke.toPx()
        val inset = stroke / 2
        val box = Size(size.width - stroke, size.height - stroke)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), box, style = Stroke(stroke))
        drawArc(
            arc,
            turn - 90f,
            ARC_DEGREES,
            false,
            Offset(inset, inset),
            box,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

/** A loader with its words beside it, for a part of a page that is still loading. */
@Composable
fun LoadingLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlineGap),
        modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Loader()
        Text(text, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A loader with its words centred under it, for a page that has nothing else to show yet. */
@Composable
fun LoadingPage(
    text: String,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Loader()
        Spacer(Modifier.height(PageGap))
        Text(
            text,
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
