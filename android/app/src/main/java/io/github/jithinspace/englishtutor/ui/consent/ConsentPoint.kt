package io.github.jithinspace.englishtutor.ui.consent

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.jithinspace.englishtutor.R

/** One point of the data notice: a short line to scan, and the approved full sentence that opens under it. */
enum class ConsentPoint(
    @DrawableRes val icon: Int,
    @StringRes val short: Int,
    @StringRes val full: Int,
) {
    Voice(R.drawable.ic_microphone, R.string.consent_voice_short, R.string.consent_voice),
    Ai(R.drawable.ic_chat_text, R.string.consent_ai_short, R.string.consent_ai),
    Keep(R.drawable.ic_server, R.string.consent_keep_short, R.string.consent_keep),
    Operator(R.drawable.ic_eye, R.string.consent_operator_short, R.string.consent_operator),
    Erase(R.drawable.ic_download, R.string.consent_erase_short, R.string.consent_erase),
}
