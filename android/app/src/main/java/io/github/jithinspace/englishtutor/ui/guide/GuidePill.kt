package io.github.jithinspace.englishtutor.ui.guide

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.audio.GuideState
import io.github.jithinspace.englishtutor.data.guide.GuideClip
import io.github.jithinspace.englishtutor.ui.components.LilyFace

private val PillShape = RoundedCornerShape(percent = 50)
private val PillHeight = 40.dp
private val TouchHeight = 48.dp
private const val ON_TINT = 0.14f
private const val RING_ALPHA = 0.3f

/**
 * The tutor's face and a speaker (join-flow spec 11): Off until tapped, On (rose outline), Speaking (solid rose with a
 * soft ring). Reads [clip] when the page opens while On, and stops when the page is left, the app goes to the
 * background, or the pill is tapped while speaking. With TalkBack on, a page is not read by itself: TalkBack reads it.
 */
@Composable
fun GuidePill(
    clip: GuideClip,
    modifier: Modifier = Modifier,
    model: GuideViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val touchExploring = rememberTouchExploring()
    LaunchedEffect(clip, touchExploring) { model.pageOpened(clip, autoRead = !touchExploring) }
    DisposableEffect(Unit) { onDispose { model.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.stop() }
    val label =
        stringResource(
            when {
                state.speaking -> R.string.guide_pill_speaking
                state.on -> R.string.guide_pill_on
                else -> R.string.guide_pill_off
            },
        )
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .height(TouchHeight)
                .clickable(role = Role.Button) { model.toggle(clip) }
                .clearAndSetSemantics {
                    contentDescription = label
                    role = Role.Button
                },
    ) {
        PillBody(state)
    }
}

@Composable
private fun PillBody(state: GuideState) {
    val rose = MaterialTheme.colorScheme.primary
    val speaking = state.speaking
    val shape = PillShape
    val base =
        Modifier
            .height(PillHeight)
            .let { if (speaking) it.border(3.dp, rose.copy(alpha = RING_ALPHA), shape).padding(3.dp) else it }
    val (fill, edge, ink) =
        when {
            speaking -> Triple(rose, rose, MaterialTheme.colorScheme.onPrimary)
            state.on -> Triple(rose.copy(alpha = ON_TINT), rose, rose)
            else ->
                Triple(
                    Color.Transparent,
                    MaterialTheme.colorScheme.outline,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                )
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            base
                .background(fill, shape)
                .border(BorderStroke(if (state.on || speaking) 2.dp else 1.5.dp, edge), shape)
                .padding(horizontal = 6.dp),
    ) {
        LilyFace(size = 28.dp, animate = false)
        Icon(
            painterResource(if (state.on || speaking) R.drawable.ic_speaker_high else R.drawable.ic_speaker_off),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun rememberTouchExploring(): Boolean {
    val context = LocalContext.current
    return remember {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        manager?.isTouchExplorationEnabled == true
    }
}

/** The pill's place on pages without Back and Skip: the same spot as in the welcome top row (right edge 68 dp). */
val GuidePillEnd = 68.dp

/** A 48 dp row with just the pill, for pages that have no Back or Skip of their own. */
@Composable
fun GuidePillRow(clip: GuideClip) {
    Box(modifier = Modifier.fillMaxWidth().height(TouchHeight)) {
        GuidePill(clip, modifier = Modifier.align(Alignment.CenterEnd).padding(end = GuidePillEnd))
    }
}
