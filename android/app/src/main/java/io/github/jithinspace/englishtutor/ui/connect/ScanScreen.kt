package io.github.jithinspace.englishtutor.ui.connect

import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.auth.InviteLink
import io.github.jithinspace.englishtutor.data.auth.parseInviteLink
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private val FrameSize = 260.dp
private val ScrimColor = Color(0xB3000000)
private val WhiteText = Color.White

/**
 * The camera page of the Connect flow (#132): reads an invite QR code on the phone, with no network. It reads only
 * `englishtutor://connect?...` links; any other QR code gets a line and the scan goes on.
 */
@Composable
internal fun ScanScreen(
    onLink: (InviteLink) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    var torchOn by remember { mutableStateOf(false) }
    var notOurs by remember { mutableStateOf(false) }
    val controller = remember { LifecycleCameraController(context) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val found = remember { AtomicBoolean(false) }
    DisposableEffect(controller) {
        val main = ContextCompat.getMainExecutor(context)
        controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        controller.setImageAnalysisAnalyzer(
            executor,
            QrAnalyzer { text ->
                val link = parseInviteLink(text)
                main.execute {
                    when {
                        link == null -> notOurs = true
                        found.compareAndSet(false, true) -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLink(link)
                        }
                    }
                }
            },
        )
        controller.bindToLifecycle(lifecycleOwner)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            executor.shutdown()
        }
    }
    LaunchedEffect(torchOn) { controller.enableTorch(torchOn) }
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { PreviewView(it).apply { this.controller = controller } },
            modifier = Modifier.fillMaxSize(),
        )
        FrameOverlay(Modifier.fillMaxSize())
        ScanTopBar(torchOn = torchOn, onTorch = { torchOn = !torchOn }, onClose = onClose)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(Spacing.page),
        ) {
            Text(
                stringResource(if (notOurs) R.string.scan_not_ours else R.string.scan_hint),
                style = SecondaryStyle,
                color = WhiteText,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.scan_type_instead), color = WhiteText)
            }
        }
    }
}

@Composable
private fun ScanTopBar(
    torchOn: Boolean,
    onTorch: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Spacing.s),
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_x), stringResource(R.string.scan_close), tint = WhiteText)
        }
        Text(
            stringResource(R.string.scan_title),
            style = MaterialTheme.typography.titleMedium,
            color = WhiteText,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        IconButton(onClick = onTorch, modifier = Modifier.size(48.dp)) {
            Icon(
                painterResource(R.drawable.ic_flashlight),
                stringResource(if (torchOn) R.string.scan_torch_off else R.string.scan_torch_on),
                tint = if (torchOn) MaterialTheme.colorScheme.primary else WhiteText,
            )
        }
    }
}

/** A dimmed scrim with a clear square and four terracotta corner marks. The frame is static. */
@Composable
private fun FrameOverlay(modifier: Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
        val side = FrameSize.toPx()
        val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f)
        drawRect(ScrimColor)
        drawRoundRect(Color.Black, topLeft, Size(side, side), CornerRadius(16.dp.toPx()), blendMode = BlendMode.Clear)
        val mark = 32.dp.toPx()
        val stroke = 4.dp.toPx()
        val right = topLeft.x + side
        val bottom = topLeft.y + side
        val corners =
            listOf(
                Triple(topLeft, 1f, 1f),
                Triple(Offset(right, topLeft.y), -1f, 1f),
                Triple(Offset(topLeft.x, bottom), 1f, -1f),
                Triple(Offset(right, bottom), -1f, -1f),
            )
        for ((origin, dx, dy) in corners) {
            drawLine(accent, origin, Offset(origin.x + dx * mark, origin.y), stroke, StrokeCap.Round)
            drawLine(accent, origin, Offset(origin.x, origin.y + dy * mark), stroke, StrokeCap.Round)
        }
    }
}
