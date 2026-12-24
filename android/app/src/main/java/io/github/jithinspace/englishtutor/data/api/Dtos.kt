package io.github.jithinspace.englishtutor.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SessionDto(
    @SerialName("session_id") val sessionId: String,
    val greeting: String,
    @SerialName("audio_format") val audioFormat: String? = null,
    @SerialName("audio_base64") val audioBase64: String? = null,
    val topic: String? = null,
    /** The name this session uses for the tutor. */
    @SerialName("tutor_name") val tutorName: String? = null,
    /** The length the session was started with; null when it has no time limit. */
    val minutes: Int? = null,
    /** True or false when the app sent a suggestion id: whether the server took it. Null: none was sent. */
    @SerialName("suggestion_accepted") val suggestionAccepted: Boolean? = null,
)

/** The body of POST /auth/redeem: the invite code and the phone's name. */
@Serializable
data class RedeemRequestDto(
    val code: String,
    @SerialName("device_name") val deviceName: String,
)

/** This phone's own token, and who it belongs to. */
@Serializable
data class RedeemDto(
    val token: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("tutor_name") val tutorName: String? = null,
)

/** The body of POST /sessions/{id}/topic. */
@Serializable
data class TopicRequestDto(
    val topic: String,
)

/** The answer to a topic change: the tutor's one line that moves there. */
@Serializable
data class TopicChangeDto(
    val topic: String,
    val reply: String,
    @SerialName("audio_format") val audioFormat: String? = null,
    @SerialName("audio_base64") val audioBase64: String? = null,
)

/** The body of POST /sessions: a topic of the learner's own, or the tutor's pick. */
@Serializable
data class SessionRequestDto(
    @SerialName("topic_mode") val topicMode: String,
    val topic: String? = null,
    /** The session length; the server ends it with a goodbye when the time is up. Left out: no time limit. */
    val minutes: Int? = null,
    /** The id of the suggestion the learner tapped; an unknown or stale id starts a normal session. */
    @SerialName("suggestion_id") val suggestionId: String? = null,
    /** Continue the topic of this earlier conversation (a new session starts; the old one is kept). */
    @SerialName("continue_session_id") val continueSessionId: String? = null,
)

@Serializable
data class CorrectionDto(
    val original: String,
    val corrected: String,
    val explanation: String,
    val pattern: String,
)

@Serializable
data class TurnDto(
    @SerialName("turn_id") val turnId: Int,
    val transcript: String,
    val reply: String,
    val corrections: List<CorrectionDto> = emptyList(),
    /** True when the reply is a goodbye: play it, then end the session. */
    @SerialName("end_session") val endSession: Boolean = false,
    @SerialName("audio_format") val audioFormat: String? = null,
    @SerialName("audio_base64") val audioBase64: String? = null,
    /** What Lily's reply asks the app to do; an unknown word is ignored. */
    val action: String? = null,
    /** The topic now in use, only when a spoken start or resume was accepted just now. */
    val topic: String? = null,
    /** The three words of today this answer ticked (#199); empty from an older server. */
    @SerialName("words_said") val wordsSaid: List<String> = emptyList(),
)

/** One word of a spoken sentence and when it is said (ms from the start of that sentence's sound). */
@Serializable
data class WordTimeDto(
    val word: String = "",
    @SerialName("start_ms") val startMs: Int = 0,
    @SerialName("end_ms") val endMs: Int = 0,
)

/** One pattern to keep working on, from GET /focus (#203). */
@Serializable
data class KeepWorkingDto(
    val pattern: String = "",
    val title: String = "",
    val state: String = "",
    val why: String = "",
    val example: String = "",
    val fix: String = "",
    val talks: Int = 0,
)

/** GET /focus: `focus` is null when there is nothing to keep working on. */
@Serializable
data class FocusOutDto(
    val focus: KeepWorkingDto? = null,
)

@Serializable
data class WordDto(
    val word: String = "",
    val meaning: String = "",
    val example: String = "",
    val said: Boolean = false,
)

/** GET /words/today, also `words` of the session end: today's three words and the week's count (#198). */
@Serializable
data class WordsTodayDto(
    val words: List<WordDto> = emptyList(),
    val said: Int = 0,
    val total: Int = 0,
    @SerialName("week_said") val weekSaid: Int = 0,
    @SerialName("week_total") val weekTotal: Int = 0,
)

@Serializable
data class FirstSoundDto(
    @SerialName("first_sound_ms") val firstSoundMs: Long,
)

@Serializable
data class ErrorPatternDto(
    val pattern: String,
    val example: String,
    val fix: String,
)

@Serializable
data class ExtendDto(
    @SerialName("minutes_left") val minutesLeft: Double = 0.0,
    @SerialName("extension_minutes") val extensionMinutes: Int = 5,
)

@Serializable
data class SessionEndDto(
    @SerialName("session_id") val sessionId: String,
    val summary: String,
    val strengths: List<String> = emptyList(),
    val errors: List<ErrorPatternDto> = emptyList(),
    @SerialName("focus_next") val focusNext: List<String> = emptyList(),
    @SerialName("focus_titles") val focusTitles: List<String> = emptyList(),
    /** Why each focus area matters to this learner, and a better way to say it; in the same order, "" for none. */
    @SerialName("focus_why") val focusWhy: List<String> = emptyList(),
    @SerialName("focus_example") val focusExample: List<String> = emptyList(),
    @SerialName("learner_words") val learnerWords: Int = 0,
    @SerialName("tutor_words") val tutorWords: Int = 0,
    @SerialName("learner_word_share") val learnerWordShare: Float = 0f,
    @SerialName("current_streak_days") val currentStreakDays: Int = 0,
    @SerialName("practised_today") val practisedToday: Boolean = false,
    /** One gentle wording tip, or null (#265). */
    @SerialName("tone_tip") val toneTip: ToneTipDto? = null,
    /** Today's three words as they stand after this talk, or null (#199). */
    val words: WordsTodayDto? = null,
    /** The words this talk ticked. */
    @SerialName("words_said") val wordsSaid: List<String> = emptyList(),
    /** One or two lines Lily says on the Summary (#299), in the order she says them. */
    val spoken: List<SpokenSummaryDto> = emptyList(),
)

@Serializable
data class SpokenSummaryDto(
    val text: String = "",
    /** Which part of the page the line is about: summary.how_it_went, went_well, worth_fixing or next_step. */
    val tag: String = "",
    /** practise_next, go_home or null: the button to light after the line. */
    val action: String? = null,
)

/** The 202 answer of `POST /sessions/{id}/end?background=true`. */
@Serializable
data class PendingDto(
    val status: String = "",
)

/** GET /sessions/{id}/summary: `result` is there once the status is `ready`. */
@Serializable
data class SummaryStatusDto(
    val status: String = "",
    val result: SessionEndDto? = null,
)

@Serializable
data class ToneTipDto(
    val kind: String = "",
    val title: String = "",
    val why: String = "",
    @SerialName("instead_of") val insteadOf: String = "",
    val example: String = "",
    val note: String = "",
)

@Serializable
data class DayStatsDto(
    val date: String,
    val sessions: Int = 0,
    val minutes: Double = 0.0,
)

@Serializable
data class RatesDto(
    @SerialName("learner_words") val learnerWords: Int = 0,
    @SerialName("fillers_per_100_words") val fillersPer100: Double? = null,
    @SerialName("restarts_per_100_words") val restartsPer100: Double? = null,
)

@Serializable
data class StatsDto(
    @SerialName("current_streak_days") val currentStreakDays: Int,
    @SerialName("practised_today") val practisedToday: Boolean,
    @SerialName("practice_days_last_7") val practiceDaysLast7: Int,
    @SerialName("minutes_last_7") val minutesLast7: Double = 0.0,
    @SerialName("last_7_days") val last7Days: List<DayStatsDto> = emptyList(),
    @SerialName("longest_streak_days") val longestStreakDays: Int = 0,
    @SerialName("practice_days_last_30") val practiceDaysLast30: Int = 0,
    @SerialName("total_sessions") val totalSessions: Int = 0,
    @SerialName("rates_last_7_days") val ratesLast7: RatesDto = RatesDto(),
    @SerialName("rates_previous_7_days") val ratesPrevious7: RatesDto = RatesDto(),
    /** The Progress page (#194); null from an older server. */
    val progress: ProgressDto? = null,
)

@Serializable
data class MetricDto(
    val value: Double? = null,
    val previous: Double? = null,
    val delta: Double? = null,
    val series: List<Double?> = emptyList(),
    val need: String? = null,
)

@Serializable
data class FillersDto(
    val direction: String? = null,
    val need: String? = null,
)

@Serializable
data class StartingPointDto(
    val since: String = "",
    val talks: Int = 0,
    val words: Int = 0,
)

@Serializable
data class UnlockDto(
    val id: String = "",
    val unlocked: Boolean = false,
    val need: String? = null,
)

@Serializable
data class MistakeDto(
    val pattern: String = "",
    val label: String = "",
    val example: String = "",
    val fix: String = "",
    val state: String = "",
    val talks: Int = 0,
)

/** `progress` in GET /stats: everything the Progress page shows, worked out by the server. */
@Serializable
data class ProgressDto(
    @SerialName("starting_point") val startingPoint: StartingPointDto? = null,
    @SerialName("talking_share") val talkingShare: MetricDto = MetricDto(),
    @SerialName("words_per_answer") val wordsPerAnswer: MetricDto = MetricDto(),
    @SerialName("different_words") val differentWords: MetricDto = MetricDto(),
    @SerialName("practice_minutes") val practiceMinutes: MetricDto = MetricDto(),
    val fillers: FillersDto = FillersDto(),
    val unlocks: List<UnlockDto> = emptyList(),
    val mistakes: List<MistakeDto> = emptyList(),
)

/** The learner's own profile (README, "The learner profile"). PUT replaces all of it, so always send every field. */
@Serializable
data class ProfileDto(
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("tutor_name") val tutorName: String? = null,
    /** The name a session gets when [tutorName] is null. Read only: the server ignores it on PUT. */
    @SerialName("default_tutor_name") val defaultTutorName: String? = null,
    val level: String? = null,
    val strictness: String? = null,
    val goals: String? = null,
    @SerialName("job_domain") val jobDomain: String? = null,
    @SerialName("native_language") val nativeLanguage: String? = null,
    val interests: List<String> = emptyList(),
    @SerialName("daily_target_minutes") val dailyTargetMinutes: Int? = null,
    /** The notice version the learner agreed to; null before consent. Read only: the server ignores it on PUT. */
    @SerialName("consent_version") val consentVersion: Int? = null,
    /** The session lengths the server offers (GET /me `session_minutes`); empty from an older server. */
    @SerialName("session_minutes") val sessionMinutes: List<Int> = emptyList(),
    /** An age bucket (`18_24`, `25_34`, `35_44`, `45_plus`, `prefer_not_to_say`), or null. */
    @SerialName("age_group") val ageGroup: String? = null,
    /** When the welcome flow was finished; null before. Read only: the server ignores it on PUT. */
    @SerialName("welcomed_at") val welcomedAt: String? = null,
    /** Whether gentle wording tips are on (#265); null from an older server, and then left out of a PUT. */
    @SerialName("wording_tips") val wordingTips: Boolean? = null,
    /** English letters for how to say the name (#278), or null. Sent back on every save (a PUT clears the rest). */
    @SerialName("name_sound") val nameSound: String? = null,
)

/** POST /me/name/speak: the spelling to say, or null to say the saved name. */
@Serializable
data class NameSpeakInDto(
    @SerialName("name_sound") val nameSound: String? = null,
)

/** The name said aloud. Both audio fields are null when the voice could not make it. */
@Serializable
data class NameSpeakOutDto(
    val spoken: String = "",
    @SerialName("audio_format") val audioFormat: String? = null,
    @SerialName("audio_base64") val audioBase64: String? = null,
)

/** The body of POST /me/welcome: which steps were answered and which skipped, never the answers. */
@Serializable
data class WelcomeDto(
    val answered: List<String>,
    val skipped: List<String>,
)

/** What the learner agreed to (README, "Consent"): the version of the notice shown, and the 18 or older tick. */
@Serializable
data class ConsentDto(
    val version: Int,
    @SerialName("adult_confirmed") val adultConfirmed: Boolean,
)

/** GET /me/keeps: the notice's own words, the same for everyone; `{tutor}` stands for the tutor's name. */
@Serializable
data class KeepsDto(
    val version: Int,
    val items: List<KeepDto>,
    @SerialName("who_sees") val whoSees: List<WhoSeesDto>,
    val always: String,
)

@Serializable
data class KeepDto(
    val id: String,
    val icon: String,
    val title: String,
    val text: String,
    val sees: String,
)

@Serializable
data class WhoSeesDto(
    val title: String,
    val text: String,
)

/** Feedback to the server (README, "Feedback"). [rating] is only sent for a session's feedback. */
@Serializable
data class FeedbackDto(
    val rating: Int? = null,
    val text: String,
    val kind: String,
    @SerialName("app_version") val appVersion: String,
    @SerialName("device_model") val deviceModel: String,
    val network: String,
    /** What the feedback is about (voice, conversation, design, speed, problem, idea); up to 3, left out when empty. */
    val topics: List<String> = emptyList(),
)

/** One line of the NDJSON stream from `POST /sessions/{id}/turns/stream` (ADR 0005); unknown types are ignored. */
@Serializable
data class StreamLineDto(
    val type: String,
    @SerialName("turn_id") val turnId: Int = 0,
    val transcript: String = "",
    val reply: String = "",
    val corrections: List<CorrectionDto> = emptyList(),
    val index: Int = -1,
    val code: String? = null,
    val format: String? = null,
    @SerialName("audio_base64") val audioBase64: String? = null,
    /** The sentence an `audio` line speaks, when the server sends it. */
    val text: String? = null,
    /** True for the "Mm-hm" clip, which has no text. */
    val ack: Boolean = false,
    /** On a `turn` line: the reply is a goodbye. */
    @SerialName("end_session") val endSession: Boolean = false,
    /** On a `turn` line: see [TurnDto.action] and [TurnDto.topic]. */
    val action: String? = null,
    val topic: String? = null,
    /** On a `turn` line: the words of today this answer ticked. */
    @SerialName("words_said") val wordsSaid: List<String> = emptyList(),
    /** On an `audio` line: when each word of [text] is said, in ms from the start of this sentence's sound. */
    val words: List<WordTimeDto> = emptyList(),
)

/** One suggestion from GET /opening. The id is opaque: send it back unchanged. */
@Serializable
data class SuggestionDto(
    val id: String,
    val type: String = "",
    val title: String = "",
    val why: String = "",
    /** Only for a resume offer: Lily's last line before the learner stopped. */
    val recap: String? = null,
)

/** One idea for Home from GET /opening (up to three). Every field but the id may be missing or new. */
@Serializable
data class IdeaDto(
    val id: String = "",
    val title: String = "",
    val why: String = "",
    val icon: String = "",
    val kind: String = "",
    @SerialName("situation_id") val situationId: String? = null,
)

/** GET /opening: what Lily would suggest now. Opening the app costs no session and no turn. */
@Serializable
data class OpeningDto(
    val kind: String = "free",
    val suggestion: SuggestionDto? = null,
    /** A plan change, in one sentence, to tell the learner once. */
    val note: String? = null,
    val actions: List<String> = emptyList(),
    /** Up to three ideas for Home; the first is the main card. Missing from an older server. */
    val suggestions: List<IdeaDto> = emptyList(),
)

@Serializable
data class PlanStepDto(
    val id: String,
    val kind: String = "",
    val title: String = "",
    val why: String = "",
)

/** GET /plan: Lily's plan, read only. */
@Serializable
data class PlanDto(
    @SerialName("focus_skill") val focusSkill: String? = null,
    val steps: List<PlanStepDto> = emptyList(),
    @SerialName("change_note") val changeNote: String? = null,
    /** One plain sentence on why this skill area is first this week; null when the server has none. */
    val reason: String? = null,
)

/** One situation card from GET /situations. Every field but the id may be missing or new. */
@Serializable
data class SituationDto(
    val id: String = "",
    val title: String = "",
    val line: String = "",
    val icon: String = "",
)

@Serializable
data class SituationListDto(
    val situations: List<SituationDto> = emptyList(),
)

/** One past conversation from GET /conversations: no text except the tutor's last line. */
@Serializable
data class ConversationDto(
    val id: String,
    val title: String = "",
    @SerialName("started_at") val startedAt: String = "",
    val minutes: Double = 0.0,
    @SerialName("learner_share") val learnerShare: Int? = null,
    @SerialName("stopped_halfway") val stoppedHalfway: Boolean = false,
    @SerialName("last_tutor_line") val lastTutorLine: String? = null,
    @SerialName("situation_id") val situationId: String? = null,
)

@Serializable
data class ConversationListDto(
    val conversations: List<ConversationDto> = emptyList(),
    /** Send as `before` to get the next page; null when there is no more. */
    @SerialName("next_before") val nextBefore: String? = null,
)

@Serializable
data class ConversationMessageDto(
    val role: String,
    val text: String,
    val at: String = "",
)

/** GET /conversations/{id}: the same fields as a list item, plus the messages. */
@Serializable
data class ConversationDetailDto(
    val id: String,
    val title: String = "",
    @SerialName("started_at") val startedAt: String = "",
    val minutes: Double = 0.0,
    @SerialName("learner_share") val learnerShare: Int? = null,
    @SerialName("stopped_halfway") val stoppedHalfway: Boolean = false,
    @SerialName("last_tutor_line") val lastTutorLine: String? = null,
    @SerialName("situation_id") val situationId: String? = null,
    val messages: List<ConversationMessageDto> = emptyList(),
)

/** The body of POST /speak: one sentence or a short paragraph, 1 to 700 characters. Nothing is stored. */
@Serializable
data class SpeakDto(
    val text: String,
)

@Serializable
data class SpokenWordDto(
    val word: String = "",
    @SerialName("start_ms") val startMs: Int = 0,
    @SerialName("end_ms") val endMs: Int = 0,
)

/** The answer of POST /speak; [words] is null when the voice gave no times (then the whole line is highlighted). */
@Serializable
data class SpeakOutDto(
    @SerialName("audio_format") val audioFormat: String = "mp3",
    @SerialName("audio_base64") val audioBase64: String = "",
    val words: List<SpokenWordDto>? = null,
)
