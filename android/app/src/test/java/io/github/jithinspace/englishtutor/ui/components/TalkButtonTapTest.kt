package io.github.jithinspace.englishtutor.ui.components

import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Jithin's phone test: a tap to speak or to send did nothing the first time. Each tap must act at once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TalkButtonTapTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(OrbState.Idle)
    private var tapMode by mutableStateOf(false)
    private var enabled by mutableStateOf(true)
    private var presses = 0
    private var tapStarts = 0
    private var sends = 0

    @Before
    fun noAnimations() {
        val app = RuntimeEnvironment.getApplication()
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    private fun show() {
        compose.setContent {
            EnglishTutorTheme {
                TalkButton(
                    state = state,
                    tapMode = tapMode,
                    enabled = enabled,
                    // As the screen does: a press starts recording, a tap keeps it on, a release sends it.
                    onPress = {
                        presses++
                        state = OrbState.Listening
                    },
                    onTapStart = {
                        tapStarts++
                        tapMode = true
                    },
                    onRelease = {
                        sends++
                        state = OrbState.Thinking
                        tapMode = false
                    },
                    onCancel = {},
                    modifier = Modifier.testTag("talk"),
                )
            }
        }
    }

    private fun tap() {
        compose.onNodeWithTag("talk").performTouchInput {
            down(center)
            up()
        }
    }

    @Test
    fun `the first tap starts recording and the very next tap sends it`() {
        show()

        tap()
        tap()

        assertEquals(1, presses)
        assertEquals(1, tapStarts)
        assertEquals("the second tap sends, not a third", 1, sends)
    }

    @Test
    fun `a tap right after the button turns on is not lost`() {
        enabled = false
        state = OrbState.Thinking
        show()

        // Her reply arrives: the button turns on and the learner taps at once.
        compose.runOnIdle {
            enabled = true
            state = OrbState.Idle
        }
        tap()

        assertEquals(1, presses)
    }
}
