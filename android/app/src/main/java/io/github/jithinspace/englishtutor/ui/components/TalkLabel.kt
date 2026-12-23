package io.github.jithinspace.englishtutor.ui.components

import androidx.annotation.StringRes
import io.github.jithinspace.englishtutor.R

/** What the line under the talk button says. It never shows two of these at once. */
enum class TalkLabel(
    @param:StringRes val text: Int,
) {
    HoldToTalk(R.string.talk_hold),
    ReleaseToSend(R.string.talk_release),
    TapToSend(R.string.talk_tap_send),
}

/** "Release to send" while a hold is being recorded, "Tap to send" in tap mode, "Hold to talk" otherwise. */
fun talkLabel(
    state: OrbState,
    tapMode: Boolean,
): TalkLabel =
    when {
        state != OrbState.Listening -> TalkLabel.HoldToTalk
        tapMode -> TalkLabel.TapToSend
        else -> TalkLabel.ReleaseToSend
    }

/** A press shorter than this is a tap: the recording stays on until the next tap. */
const val TAP_MAX_MILLIS = 250L

/** In hold mode, sliding the finger this far (dp) from where it went down cancels the recording. */
const val SLIDE_CANCEL_DP = 80f
