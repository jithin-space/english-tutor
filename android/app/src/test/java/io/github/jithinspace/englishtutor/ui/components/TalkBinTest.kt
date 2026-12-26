package io.github.jithinspace.englishtutor.ui.components

import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.data.settings.TalkMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Recording by hold: sliding onto the bin and letting go deletes, letting go anywhere else sends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TalkBinTest {
    /** The petals breathe for ever while idle; with animations off, as the journey tests do, Compose can go idle. */
    @get:Rule(order = 0)
    val noAnimations: TestRule =
        object : ExternalResource() {
            override fun before() {
                val app = RuntimeEnvironment.getApplication()
                Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            }
        }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private var state by mutableStateOf(OrbState.Idle)
    private var sent = 0
    private var deleted = 0
    private var overBin = false

    private fun show() {
        compose.setContent {
            Box(Modifier.size(400.dp), contentAlignment = Alignment.Center) {
                TalkButton(
                    state = state,
                    tapMode = false,
                    enabled = true,
                    talkMode = TalkMode.Hold,
                    onPress = { state = OrbState.Listening },
                    onTapStart = {},
                    onRelease = { sent++ },
                    onCancel = { deleted++ },
                    onOverBin = { overBin = it },
                    modifier = Modifier.testTag("talk"),
                )
            }
        }
    }

    @Test
    fun `sliding onto the bin and letting go deletes and sends nothing`() {
        show()

        compose.onNodeWithTag("talk").performTouchInput {
            down(center)
            advanceEventTime(600)
            moveTo(Offset(center.x - BIN_DISTANCE_DP.dp.toPx(), center.y))
            advanceEventTime(100)
            up()
        }

        assertEquals(1, deleted)
        assertEquals(0, sent)
    }

    @Test
    fun `letting go on the button itself sends`() {
        show()

        compose.onNodeWithTag("talk").performTouchInput {
            down(center)
            advanceEventTime(600)
            up()
        }

        assertEquals(1, sent)
        assertEquals(0, deleted)
    }

    @Test
    fun `sliding to the right, away from the bin, still sends`() {
        show()

        compose.onNodeWithTag("talk").performTouchInput {
            down(center)
            advanceEventTime(600)
            moveTo(Offset(center.x + BIN_DISTANCE_DP.dp.toPx(), center.y))
            up()
        }

        assertEquals(1, sent)
        assertEquals(0, deleted)
    }

    @Test
    fun `sliding onto the bin and back before letting go sends`() {
        show()

        compose.onNodeWithTag("talk").performTouchInput {
            down(center)
            advanceEventTime(600)
            moveTo(Offset(center.x - BIN_DISTANCE_DP.dp.toPx(), center.y))
            advanceEventTime(100)
            moveTo(center)
            up()
        }

        assertEquals(1, sent)
        assertEquals(0, deleted)
    }
}
