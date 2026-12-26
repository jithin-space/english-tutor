package io.github.jithinspace.englishtutor.data

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.Flow

/** Spoken audio returned by the server, for example an MP3 of the tutor's reply. */
class ReplyAudio(
    val bytes: ByteArray,
    val format: String,
    /** The sentence this clip speaks, when the server sends it (streamed replies); null for the "Mm-hm" clip. */
    val text: String? = null,
    /** True for the short "Mm-hm" clip that plays while the tutor thinks. It is not part of the reply text. */
    val ack: Boolean = false,
    /** When each word of [text] is said (ms from the start of this clip); empty when the voice sent no times. */
    val words: List<WordTime> = emptyList(),
)

/** One word of a spoken sentence and when it is said, in ms from the start of that sentence's sound. */
data class WordTime(
    val word: String,
    val startMs: Int,
    val endMs: Int,
)

data class SessionStart(
    val sessionId: String,
    val greeting: String,
    val audio: ReplyAudio?,
    /** The topic the learner chose, or null when the tutor picked. */
    val topic: String? = null,
    /** The tutor's name in this session, or null when the server did not say. */
    val tutorName: String? = null,
    /** The session length in minutes, or null when it has no time limit. */
    val minutes: Int? = null,
    /** Whether the server took the suggestion id that was sent; null when none was sent. */
    val suggestionAccepted: Boolean? = null,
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
) {
    /** The corrected words without a final . , ! or ?, so "you., not you know" reads "you, not you know". */
    val correctedForJoin: String get() = corrected.trimEnd('.', ',', '!', '?', ' ')

    /** The original words without a final . , ! or ?, for the same reason. */
    val originalForJoin: String get() = original.trimEnd('.', ',', '!', '?', ' ')
}

data class TurnResult(
    val transcript: String,
    val reply: String,
    val corrections: List<Correction>,
    val audio: ReplyAudio?,
    /** The server's id of this turn; the first-sound report names it. */
    val turnId: Int = 0,
    /**
     * The reply, spoken sentence by sentence, as the server sends it (null: use [audio], one file). The flow
     * ends when the stream ends, also when it breaks: the text is already complete, so no error is raised.
     */
    val chunks: Flow<ReplyAudio>? = null,
    /** Closes the connection behind [chunks]. Safe to call more than once, also when the flow never ran. */
    val release: () -> Unit = {},
    /**
     * Set for an early stream (ADR 0005, phase 2): the sound starts before the text, so [transcript] and [reply] are
     * empty here and the real turn arrives later, or a failure when the tutor failed after the first sentence.
     */
    val textLater: Deferred<Outcome<TurnResult>>? = null,
    /** True when the reply is a goodbye: the app plays it, then ends the session. */
    val endSession: Boolean = false,
    /** The words of today this answer ticked (#199); empty when none or from an older server. */
    val wordsSaid: List<String> = emptyList(),
    /** What the reply asks the app to do; [LilyAction.None] when it asks nothing or the action is unknown. */
    val action: LilyAction = LilyAction.None,
    /** The topic now in use, set only when a spoken start or resume was accepted just now. */
    val topic: String? = null,
    /** The learner's words as the server heard them, sent before any sound (early stream with `X-Stream-Heard`). */
    val heard: String? = null,
)

/** What Lily's reply can ask the app to do. The app obeys only this list; a word it does not know is [None]. */
enum class LilyAction(
    val wire: String,
) {
    None("none"),
    StartActivity("start_activity"),
    ResumeActivity("resume_activity"),
    ShowProgress("show_progress"),
    ShowPlan("show_plan"),
    ChangePlan("change_plan"),
    ;

    companion object {
        fun parse(word: String?): LilyAction = entries.firstOrNull { it.wire == word } ?: None
    }
}

/** What Lily suggests: [type] is a closed list on the server, but an unknown one is still shown by its [title]. */
data class Suggestion(
    val id: String,
    val type: String,
    val title: String,
    val why: String,
    /** Lily's last line, only for a resume offer. */
    val recap: String? = null,
) {
    val isResume: Boolean get() = recap != null
}

/**
 * One idea on Home: the main card or one of "More ideas". [icon] and [kind] are closed lists on the server, but
 * an unknown value is still shown (a neutral icon). [id] goes back unchanged when the idea is started.
 */
data class Idea(
    val id: String,
    val title: String,
    val why: String,
    val icon: String,
    val kind: String,
)

/** GET /opening. With no [suggestion], Home keeps its normal Start button. */
data class Opening(
    val suggestion: Suggestion?,
    /** A plan change in one sentence, to tell once. */
    val note: String?,
    /** Up to three ideas, the first is the main card. From an older server: the one [suggestion], if any. */
    val ideas: List<Idea> = emptyList(),
)

data class PlanStep(
    val id: String,
    val title: String,
    val why: String,
)

/** A past conversation for the list: no text except the tutor's last line (GET /conversations). */
data class Conversation(
    val id: String,
    /** The topic or card title, or "Free talk". */
    val title: String,
    val startedAt: java.time.Instant?,
    val minutes: Float,
    /** The learner's share of the spoken words, 0 to 100; null when nothing was spoken. */
    val learnerShare: Int?,
    /** Cut off, not ended on purpose. */
    val stoppedHalfway: Boolean,
    val lastTutorLine: String?,
    val situationId: String?,
)

/** One line of a past conversation. */
data class ConversationMessage(
    val fromLearner: Boolean,
    val text: String,
)

data class ConversationDetail(
    val conversation: Conversation,
    val messages: List<ConversationMessage>,
)

/** One page of the list; [nextBefore] goes back to the server as `before` for the next page, null at the end. */
data class ConversationPage(
    val items: List<Conversation>,
    val nextBefore: String?,
)

/** A situation card (a role-play): [id] starts it as the suggestion `c:<id>`, [icon] is an icon key. */
data class Situation(
    val id: String,
    val title: String,
    val line: String,
    val icon: String,
) {
    /** The `suggestion_id` that starts a session on this card. */
    val suggestionId: String get() = "c:$id"
}

data class LearnerPlan(
    val focusSkill: String?,
    val steps: List<PlanStep>,
    val changeNote: String?,
    /** Why Lily put this skill area first, one sentence; null: say nothing. */
    val reason: String? = null,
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
    /** The Progress page's numbers; null from an older server (the page then keeps its simple look). */
    val progress: Progress? = null,
)

/** One Progress measure: [value] is null while [need] says what is still missing ("5 answers"). */
data class Metric(
    val value: Double? = null,
    /** Last week's value, only when both weeks have enough words. */
    val previous: Double? = null,
    /** [value] minus [previous]; null when the weeks cannot be compared. */
    val delta: Double? = null,
    /** The last 7 days, oldest first; null = no data that day. */
    val series: List<Double?> = emptyList(),
    val need: String? = null,
)

/** Fillers and restarts are only a direction, never a number: speech recognition may drop them. */
enum class Direction { Down, Steady, Up }

data class FillersTrend(
    val direction: Direction? = null,
    val need: String? = null,
)

data class StartingPoint(
    val since: java.time.LocalDate?,
    val talks: Int,
    val words: Int,
)

/** What unlocks next on Progress ("trends", "fillers", "mistakes") and what is still needed. */
data class Unlock(
    val id: String,
    val unlocked: Boolean,
    val need: String?,
)

enum class MistakeState { Working, CameBack, Fixed }

data class Mistake(
    val pattern: String,
    val label: String,
    val example: String,
    val fix: String,
    val state: MistakeState,
    /** In how many talks it showed up. */
    val talks: Int,
)

data class Progress(
    val startingPoint: StartingPoint?,
    val talkingShare: Metric,
    val wordsPerAnswer: Metric,
    val differentWords: Metric,
    val practiceMinutes: Metric,
    val fillers: FillersTrend,
    val unlocks: List<Unlock>,
    val mistakes: List<Mistake>,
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

/** One gentle tip about polite wording for the Summary (#265): words only, never a score. */
data class ToneTip(
    val kind: String,
    val title: String,
    val why: String,
    val insteadOf: String,
    val example: String,
    val note: String,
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
    val toneTip: ToneTip? = null,
    /** Today's three words as they stand after this talk; null when there are none (#199). */
    val words: TodayWords? = null,
    /** The words this talk ticked, lower case as the server sends them. */
    val wordsSaid: List<String> = emptyList(),
    /** What Lily says on this page, in order (#299); empty from an older server. */
    val spoken: List<SummaryLine> = emptyList(),
    /** Why each focus area matters, and a better way to say it (same order as [focusNext]); "" for none. */
    val focusWhy: List<String> = emptyList(),
    val focusExample: List<String> = emptyList(),
) {
    val hasSpeech: Boolean get() = learnerWords + tutorWords > 0
}

/** The sentences as one file for "replay", or null when the formats differ (then the replay stays silent). */
fun List<ReplyAudio>.joined(): ReplyAudio? {
    val format = firstOrNull()?.format ?: return null
    if (any { it.format != format }) return null
    return ReplyAudio(fold(ByteArray(0)) { all, part -> all + part.bytes }, format)
}

/** One of today's three words: [meaning] and [example] are shown when the learner taps it; [said] once they used it. */
data class TodayWord(
    val word: String,
    val meaning: String,
    val example: String,
    val said: Boolean,
)

/** Today's three words and how the week is going ("9 of 12"). Never empty: no words means no [TodayWords]. */
data class TodayWords(
    val words: List<TodayWord>,
    val said: Int,
    val total: Int,
    val weekSaid: Int,
    val weekTotal: Int,
)

/** The part of the Summary a spoken line is about; the page scrolls to it and lights it while the line plays. */
enum class SummaryPart { HowItWent, WentWell, WorthFixing, NextStep }

/** The button to light after a spoken line; nothing starts without a tap. */
enum class SummaryAction { PractiseNext, GoHome }

/** One line Lily says on the Summary, with the part it is about and the button it points to. */
data class SummaryLine(
    val text: String,
    val part: SummaryPart?,
    val action: SummaryAction?,
)

/** Where a summary prepared in the background stands (#291). */
sealed interface SummaryStatus {
    data object Pending : SummaryStatus

    data class Ready(
        val summary: SessionSummary,
    ) : SummaryStatus

    data object Failed : SummaryStatus
}

/** Where a pattern stands: still being worked on, or it came back after seeming fixed. */
enum class KeepWorkingState { Working, CameBack }

/** The one pattern Lily suggests to keep working on (#203). [title] is also the topic when the learner practises it. */
data class KeepWorking(
    val title: String,
    val state: KeepWorkingState,
    val why: String,
    val example: String,
    val fix: String,
    val talks: Int,
)
