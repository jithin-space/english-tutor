package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.GettingReadyStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import kotlinx.coroutines.delay

private const val TIP_MILLIS = 6_000L
private val TIPS =
    listOf(
        R.string.wait_tip_short,
        R.string.wait_tip_words,
        R.string.wait_tip_mistake,
        R.string.wait_tip_pace,
    )

/**
 * The page while a session starts (practice-start-spec-v1): one status line, a tip that changes now and then, and
 * after 20 seconds "Taking longer than usual" with "Try again". Cancel is in the top bar.
 */
@Composable
internal fun StartWaiting(
    slow: Boolean,
    onTryAgain: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(if (slow) R.string.start_slow_title else R.string.practice_getting_ready, tutorName()),
            style = GettingReadyStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (slow) {
            Text(
                stringResource(R.string.start_slow_hint),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            PrimaryButton(text = stringResource(R.string.start_try_again), onClick = onTryAgain)
        }
        if (!slow) SkeletonLines()
        WaitTip()
    }
}

/** Where her words will appear: three quiet bars in the surface colour (a picture only, nothing for TalkBack). */
@Composable
private fun SkeletonLines() {
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.s).clearAndSetSemantics {},
    ) {
        listOf(1f, SKELETON_MEDIUM, SKELETON_SHORT).forEach { share ->
            Box(
                Modifier
                    .fillMaxWidth(share)
                    .height(SKELETON_HEIGHT)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(SKELETON_RADIUS)),
            )
        }
    }
}

private const val SKELETON_MEDIUM = 0.85f
private const val SKELETON_SHORT = 0.55f
private val SKELETON_HEIGHT = 16.dp
private val SKELETON_RADIUS = 8.dp

/** One fixed tip at a time under "WHILE YOU WAIT"; they take turns. */
@Composable
private fun WaitTip() {
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(TIP_MILLIS)
            index = (index + 1) % TIPS.size
        }
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.m),
    ) {
        Column(modifier = Modifier.padding(Spacing.m)) {
            Text(
                stringResource(R.string.wait_eyebrow),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(TIPS[index], tutorName()),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = Spacing.s),
            )
        }
    }
}

/**
 * Top right while a session starts, in place of "End session": a round 40 dp button with a cross (48 dp to touch). It
 * works at once and starts nothing. No word "Cancel": TalkBack says "Leave".
 */
@Composable
internal fun CancelStartButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val leave = stringResource(R.string.start_leave)
    IconButton(onClick = onClick, modifier = modifier.size(48.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(40.dp)
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
        ) {
            Icon(
                painterResource(R.drawable.ic_x),
                contentDescription = leave,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
