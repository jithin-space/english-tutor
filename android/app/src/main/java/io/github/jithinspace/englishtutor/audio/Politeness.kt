package io.github.jithinspace.englishtutor.audio

import android.content.Context
import android.media.AudioManager
import android.view.accessibility.AccessibilityManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Whether Lily may speak a page now. She stays silent when the phone, a call or a screen reader is already talking. */
interface Politeness {
    fun mustStaySilent(): Boolean
}

/**
 * Silent or vibrate, the media volume at 0, a call, other audio playing, or TalkBack on (it reads the same words as
 * text): no speech. Reading the phone's state needs no permission.
 */
class AndroidPoliteness
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : Politeness {
        override fun mustStaySilent(): Boolean {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            val quiet =
                audio != null &&
                    (
                        audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
                            audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 ||
                            audio.mode != AudioManager.MODE_NORMAL ||
                            audio.isMusicActive
                    )
            return quiet || accessibility?.isTouchExplorationEnabled == true
        }
    }
