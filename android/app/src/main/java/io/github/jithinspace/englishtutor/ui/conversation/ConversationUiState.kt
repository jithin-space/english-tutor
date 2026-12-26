package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Correction
import io.github.jithinspace.englishtutor.data.PracticeDay
import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.TutorError

enum class Phase { Idle, Starting, Active, Ending, Ended }

sealed interface ChatMessage {
    val id: Long

    data class Tutor(
        override val id: Long,
        val text: String,
        val audio: ReplyAudio?,
    ) : ChatMessage

    /** A line in the transcript where the learner moved to another topic (#101). */
    data class TopicChange(
        override val id: Long,
        val topic: String,
    ) : ChatMessage

    data class Learner(
        override val id: Long,
        val transcript: String,
        val corrections: List<Correction>,
    ) : ChatMessage
}

/** The two things Lily can offer to show; the app never opens either by itself. */
enum class ActionChip { Progress, Plan }

/** Short hints that are not server errors. */
enum class Notice { TooShort, MicPermissionDenied, MicUnavailable, Cancelled, TooLong }

/** What the learner did with the wording tip on the Summary. */
enum class TipAnswer { Dismissed, Practising }

/** What "Retry" does after a failure. */
enum class RetryAction { StartSession, SendTurn, EndSession, ExtendSession }

data class ConversationUiState(
    val isConfigured: Boolean = true,
    val phase: Phase = Phase.Idle,
    val messages: List<ChatMessage> = emptyList(),
    val isRecording: Boolean = false,
    /** True when the learner tapped to start: the recording stays on until a second tap sends it (or Cancel). */
    val tapMode: Boolean = false,
    /**
     * The words of the streamed reply spoken so far: a sentence is added when its sound starts, so the text is never
     * ahead of the voice. Null when nothing is being revealed (then the whole message shows).
     */
    val liveText: String? = null,
    /** The sentence being said now, whose last words of [liveText] it is; null between sentences and when idle. */
    val saying: SayingSentence? = null,
    /** When the learner's turn started waiting for a reply (monotonic ms), or null when nothing is pending. */
    val sendingSinceMillis: Long? = null,
    val playingMessageId: Long? = null,
    val error: TutorError? = null,
    val retryAction: RetryAction? = null,
    val notice: Notice? = null,
    val summary: SessionSummary? = null,
    /** The id of the session [summary] is about; feedback on the Summary belongs to it. */
    val summarySessionId: String? = null,
    /** The last seven days (oldest first) for the Summary's week card; empty until loaded or from an old server. */
    val week: List<PracticeDay> = emptyList(),
    /** True when a turn has been waiting a long time, so the status line can mention the network. */
    val slowNetwork: Boolean = false,
    /** Monotonic ms when the tutor's greeting arrived; the session timer counts from here. */
    val timerStartMillis: Long? = null,
    /** The session time kept once the session is ending, so the timer stops. */
    val frozenElapsedMillis: Long? = null,
    /** The topic of this session when the learner chose one (#101); null when the tutor picked. */
    val topic: String? = null,
    /** True while the tutor is moving to a new topic. */
    val changingTopic: Boolean = false,
    /** The topic the server could not set; the line "Couldn't set the topic." offers to try it again. */
    val topicFailed: String? = null,
    /** The tutor's name in this session, from the server; null until the session has started. */
    val tutorName: String? = null,
    /** The session length in minutes, or null when it has no time limit; the timer then counts down. */
    val minutes: Int? = null,
    /** Minutes added by "5 more minutes" (#188); the clock counts down from the length plus these. */
    val extraMinutes: Int = 0,
    /** The goodbye came because the time ran out (not because the learner said goodbye): offer 5 more minutes. */
    val timeUp: Boolean = false,
    /** True once a reply said goodbye: after it is heard, the session ends unless the learner keeps practising. */
    val endsAfterReply: Boolean = false,
    /** A shortcut Lily's last reply offered ("Show my progress", "See my plan"); the learner decides to tap it. */
    val actionChip: ActionChip? = null,
    /** The summary is taking longer than 20 seconds (#291): the page says so and keeps waiting. */
    val summarySlow: Boolean = false,
    /** The summary has taken over 90 seconds: a short talk then gets a way out (it is not listed in Progress). */
    val summaryLong: Boolean = false,
    /** The server could not prepare the summary, or its answers did not come: the page offers "Try again". */
    val summaryFailed: Boolean = false,
    /** The words of today that answers in this talk have ticked so far, lower case (#199). */
    val wordsSaid: Set<String> = emptySet(),
    /** The answer to the wording tip, once given; the card then goes (Not for me) or says it is in the plan. */
    val tipAnswer: TipAnswer? = null,
    /** The last answer to the tip did not reach the server: the card stays and says so. */
    val tipProblem: Boolean = false,
    /** True when a start has taken more than 20 seconds: the page offers "Try again". */
    val startSlow: Boolean = false,
    /** True for a talk that continues an earlier one: its earlier turns are not in the app (no word count). */
    val resumed: Boolean = false,
) {
    /** The goodbye has been heard: time to show "Keep practising" and end the session. */
    val goodbyeHeard: Boolean get() = endsAfterReply && playingMessageId == null && phase == Phase.Active

    /** The session length with any extra minutes, or null when it has no time limit. */
    val totalMinutes: Int? get() = minutes?.plus(extraMinutes)

    /** The time-is-up card is showing: the goodbye was heard and the time had run out. */
    val timeUpShown: Boolean get() = goodbyeHeard && timeUp

    val isSending: Boolean get() = sendingSinceMillis != null

    /**
     * How many times the learner has spoken in this talk (a turn that heard words). A turn still being sent counts
     * as one, even before its words have come back: ending then must not throw it away as "said nothing".
     */
    val learnerTurns: Int
        get() =
            messages
                .count {
                    it is ChatMessage.Learner && it.transcript.isNotBlank()
                }.coerceAtLeast(if (isSending) 1 else 0)

    /**
     * The tutor's voice is really heard: a reply is playing and either its first sentence has started (the words are
     * then in [liveText]) or the message already has its text (a replay). An early reply has no text and no sound
     * for a moment while its first sentence loads: then nothing is heard yet and the page must not say so.
     */
    val tutorHeard: Boolean
        get() = playingMessageId != null && (liveText != null || question?.text?.isNotBlank() == true)

    /** The tutor's latest words: the question in focus. */
    val question: ChatMessage.Tutor? get() = messages.lastOrNull { it is ChatMessage.Tutor } as? ChatMessage.Tutor

    /** The learner's latest sentence, with its correction notes. */
    val yourWords: ChatMessage.Learner?
        get() = messages.lastOrNull { it is ChatMessage.Learner } as? ChatMessage.Learner

    /** Everything before the exchange in focus, oldest first. */
    val earlier: List<ChatMessage> get() = messages.filter { it !== question && it !== yourWords }

    val canTalk: Boolean
        get() = phase == Phase.Active && !isSending && !changingTopic

    /** True when "Another topic" may be offered: a running session with nothing else pending. */
    val canChangeTopic: Boolean
        get() = phase == Phase.Active && !isSending && !isRecording && !changingTopic
}

/**
 * A clock that only moves forward, in milliseconds. Not related to the time of day. It does not advance while the
 * phone is in deep sleep, so a session left in the background shows less time than really passed.
 */
internal fun monotonicMillis(): Long = System.nanoTime() / NANOS_PER_MILLI

private const val NANOS_PER_MILLI = 1_000_000L

/** The [index]th sentence of [text], used when the server did not send the sentence with its audio. */
internal fun sentenceAt(
    text: String,
    index: Int,
): String? = if (text.isBlank()) null else text.trim().split(SENTENCE_BREAK).getOrNull(index)

private val SENTENCE_BREAK = Regex("(?<=[.!?])\\s+")
