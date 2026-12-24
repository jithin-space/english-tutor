package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The DataStore values that belong to one person, not to the phone. Sign-out, a refused token and joining as
 * someone else remove all of them, so a second learner never inherits the first one's session length, topics,
 * focus areas or unsent feedback. Device settings (theme, talk button, faster replies, server address) are not here.
 * A new per-person value goes in this list, or it will outlive its person.
 */
internal object UserData {
    val FOCUS_AREAS = stringPreferencesKey("focus_areas")
    val SESSION_MINUTES = intPreferencesKey("session_minutes")
    val RECENT_TOPICS = stringPreferencesKey("recent_topics")
    val FEEDBACK_QUEUE = stringPreferencesKey("feedback_queue")
    val LATE_SUMMARY = stringPreferencesKey("late_summary")

    val ALL: List<Preferences.Key<*>> =
        listOf(FOCUS_AREAS, SESSION_MINUTES, RECENT_TOPICS, FEEDBACK_QUEUE, LATE_SUMMARY)
}
