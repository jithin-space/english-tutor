package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion
import kotlinx.coroutines.delay

/** Where a patch sits on the 512 px photo (from Arjun's lily_face_patches.json). */
private class Patch(
    val res: Int,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
)

private const val PHOTO_PX = 512f
private const val FRAME_MS = 33L
private const val SWAY_MIN_SIZE_DP = 100
private const val SWAY_DEGREES = 0.5f
private const val SWAY_DP = 3f
private const val SWAY_PERIOD_MS = 4_000f
private val RING = 2.dp
private val RING_SPEAKING = 3.dp
private val RING_GAP = 2.dp

private val FacePatch = Patch(R.drawable.lily_face, 0, 0, PHOTO_PX.toInt(), PHOTO_PX.toInt())
private val MouthPatches =
    mapOf(
        LilyMouth.Half to Patch(R.drawable.lily_mouth_half, 80, 168, 327, 256),
        LilyMouth.Ah to Patch(R.drawable.lily_mouth_ah, 80, 168, 327, 256),
        LilyMouth.Oo to Patch(R.drawable.lily_mouth_oo, 80, 168, 327, 256),
        LilyMouth.Ee to Patch(R.drawable.lily_mouth_ee, 72, 160, 345, 271),
    )
private val EyePatches =
    mapOf(
        LilyEyes.Half to Patch(R.drawable.lily_eyes_half, 128, 104, 235, 107),
        LilyEyes.Closed to Patch(R.drawable.lily_eyes_closed, 128, 104, 235, 107),
    )

/**
 * Lily's face in a circle with a ring in the accent colour (thicker while she speaks). The still photo is the base;
 * the eyes and mouth are small patches laid on it. She blinks now and then. With [speaking] true and a [level] (the
 * loudness of her audio, 0 to 1) the mouth follows the sound, or the words when [wordMouth] has a shape. With
 * reduce-motion on, or [animate] false, only the still photo shows. Decorative: TalkBack skips it.
 */
@Composable
fun LilyFace(
    size: Dp,
    modifier: Modifier = Modifier,
    speaking: Boolean = false,
    level: State<Float>? = null,
    animate: Boolean = true,
    wordMouth: State<LilyMouth?>? = null,
) {
    val moving = animate && !rememberReduceMotion()
    val images = rememberImages()
    val eyes = if (moving) rememberBlink() else LilyEyes.Open
    val byLoudness = if (moving && speaking) rememberMouth(level) else LilyMouth.Closed
    // The mouth from the word times, when there are some; else from the loudness of the sound.
    val mouth = if (moving && speaking) wordMouth?.value ?: byLoudness else byLoudness
    val ring = if (speaking) RING_SPEAKING else RING
    val gap = ringGap()
    val sway = rememberSway(moving && speaking && size.value >= SWAY_MIN_SIZE_DP)
    Canvas(
        modifier
            .size(size)
            .border(ring, MaterialTheme.colorScheme.primary, CircleShape)
            .padding(ring + gap)
            .clip(CircleShape)
            .graphicsLayer {
                rotationZ = sway() * SWAY_DEGREES
                translationX = sway() * SWAY_DP * density
            }.clearAndSetSemantics {},
    ) {
        val scale = this.size.minDimension / PHOTO_PX
        drawPhoto(images, scale, FacePatch)
        EyePatches[eyes]?.let { drawPhoto(images, scale, it) }
        MouthPatches[mouth]?.let { drawPhoto(images, scale, it) }
    }
}

/** A gap in the page colour between the ring and the photo in dark mode, so the photo does not blend into the page. */
@Composable
private fun ringGap() = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) RING_GAP else 0.dp

private fun DrawScope.drawPhoto(
    images: Map<Int, ImageBitmap>,
    scale: Float,
    patch: Patch,
) {
    val image = images[patch.res] ?: return
    drawImage(
        image,
        dstOffset = IntOffset((patch.x * scale).toInt(), (patch.y * scale).toInt()),
        dstSize = IntSize((patch.w * scale).toInt() + 1, (patch.h * scale).toInt() + 1),
        filterQuality = FilterQuality.High,
    )
}

/** Decodes the patch pictures once and keeps them while the face is on screen. */
@Composable
private fun rememberImages(): Map<Int, ImageBitmap> {
    val all = listOf(FacePatch) + MouthPatches.values + EyePatches.values
    val loaded = all.associate { it.res to ImageBitmap.imageResource(it.res) }
    return remember(loaded) { loaded }
}

@Composable
private fun rememberBlink(): LilyEyes {
    var eyes by remember { mutableStateOf(LilyEyes.Open) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(nextBlinkDelay())
            for ((shape, ms) in BlinkFrames) {
                eyes = shape
                delay(ms)
            }
            eyes = LilyEyes.Open
        }
    }
    return eyes
}

@Composable
private fun rememberMouth(level: State<Float>?): LilyMouth {
    var mouth by remember { mutableStateOf(LilyMouth.Closed) }
    LaunchedEffect(level) {
        val tracker = MouthTracker()
        while (true) {
            mouth = tracker.update(System.currentTimeMillis(), level?.value ?: 0f)
            delay(FRAME_MS)
        }
    }
    return mouth
}

/** A slow back-and-forth between -1 and 1, one cycle every 4 seconds; 0 when [enabled] is false. */
@Composable
private fun rememberSway(enabled: Boolean): () -> Float {
    var phase by remember { mutableStateOf(0f) }
    LaunchedEffect(enabled) {
        if (!enabled) {
            phase = 0f
            return@LaunchedEffect
        }
        val start = System.currentTimeMillis()
        while (true) {
            val t = (System.currentTimeMillis() - start) % SWAY_PERIOD_MS.toLong()
            phase = kotlin.math.sin(2.0 * Math.PI * t / SWAY_PERIOD_MS).toFloat()
            delay(FRAME_MS)
        }
    }
    return { phase }
}
