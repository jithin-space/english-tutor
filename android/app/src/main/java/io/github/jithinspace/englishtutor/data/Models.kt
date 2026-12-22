package io.github.jithinspace.englishtutor.data

/** Spoken audio returned by the server, for example an MP3 of the tutor's reply. */
class ReplyAudio(
    val bytes: ByteArray,
    val format: String,
)

data class SessionStart(
    val sessionId: String,
    val greeting: String,
    val audio: ReplyAudio?,
    /** The topic the learner chose, or null when the tutor picked. */
    val topic: String? = null,
    /** The tutor's name in this session, or null when the server did not say. */
    val tutorName: String? = null,
)

/** The tutor's line after the learner changed the topic of a running session. */
data class TopicChange(
    val topic: String,
    val reply: String,
    val audio: ReplyAudio?,
)

data class Correction(
    val original: String,
    val corrected: String,
    val explanation: String,
)

data class TurnResult(
    val transcript: String,
    val reply: String,
    val corrections: List<Correction>,
    val audio: ReplyAudio?,
    /** The server's id of this turn; the first-sound report names it. */
    val turnId: Int = 0,
)

/** One practice day from GET /stats; [sessions] counts practice sessions started that day. */
data class PracticeDay(
    val date: java.time.LocalDate,
    val sessions: Int,
    /** Practice minutes that day (whole sessions, at most 60 each); 0 for an old server. */
    val minutes: Double = 0.0,
)

data class PracticeStats(
    val currentStreakDays: Int,
    val practisedToday: Boolean,
    val practiceDaysLast7: Int,
    /** Oldest first, ending today. */
    val last7Days: List<PracticeDay>,
    val longestStreakDays: Int = 0,
    val practiceDaysLast30: Int = 0,
    val totalSessions: Int = 0,
    val thisWeek: SpeakingRates = SpeakingRates(),
    val lastWeek: SpeakingRates = SpeakingRates(),
    /** Practice minutes in the last 7 days; 0 for an old server. */
    val minutesLast7: Double = 0.0,
)

/** Fillers and restarts per 100 spoken words; null when nothing was said in that week. */
data class SpeakingRates(
    val fillersPer100: Double? = null,
    val restartsPer100: Double? = null,
)

/** Something to work on, kept from the last finished session. [example] and [fix] may be empty. */
data class FocusArea(
    val title: String,
    val example: String = "",
    val fix: String = "",
    /** The full wording when [title] is a shortened form of it; empty when the title says it all. */
    val detail: String = "",
)

data class ErrorNote(
    val pattern: String,
    val example: String,
    val fix: String,
)

data class SessionSummary(
    val summary: String,
    val strengths: List<String>,
    val errors: List<ErrorNote>,
    val focusNext: List<String>,
    /** A title of at most 3 words for each entry of [focusNext], same order; empty from an old server. */
    val focusTitles: List<String> = emptyList(),
    val learnerWords: Int = 0,
    val tutorWords: Int = 0,
    /** The learner's share of all words spoken, 0 to 1. */
    val learnerWordShare: Float = 0f,
    val currentStreakDays: Int = 0,
    val practisedToday: Boolean = false,
) {
    val hasSpeech: Boolean get() = learnerWords + tutorWords > 0
}
