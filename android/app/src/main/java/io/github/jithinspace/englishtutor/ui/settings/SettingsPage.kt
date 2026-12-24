package io.github.jithinspace.englishtutor.ui.settings

import io.github.jithinspace.englishtutor.R

/** The four small pages the Settings hub opens (option A): each holds a few related rows. */
enum class SettingsPage(
    val icon: Int,
    val title: Int,
    val hint: Int,
) {
    Practice(R.drawable.ic_microphone, R.string.tile_practice, R.string.tile_practice_hint),
    Look(R.drawable.ic_speaker_high, R.string.tile_look, R.string.tile_look_hint),
    Data(R.drawable.ic_download, R.string.tile_data, R.string.tile_data_hint),
    Feedback(R.drawable.ic_chat_text, R.string.tile_feedback, R.string.tile_feedback_hint),
}
