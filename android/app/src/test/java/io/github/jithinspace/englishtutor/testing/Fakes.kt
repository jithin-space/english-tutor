package io.github.jithinspace.englishtutor.testing

import io.github.jithinspace.englishtutor.audio.AudioCompressor
import io.github.jithinspace.englishtutor.audio.CompressedAudio
import io.github.jithinspace.englishtutor.audio.Player
import io.github.jithinspace.englishtutor.audio.Recorder
import io.github.jithinspace.englishtutor.audio.Recording
import io.github.jithinspace.englishtutor.data.ConnectionChecker
import io.github.jithinspace.englishtutor.data.ConnectionResult
import io.github.jithinspace.englishtutor.data.ConversationDetail
import io.github.jithinspace.englishtutor.data.ConversationPage
import io.github.jithinspace.englishtutor.data.Extension
import io.github.jithinspace.englishtutor.data.FocusArea
import io.github.jithinspace.englishtutor.data.LearnerPlan
import io.github.jithinspace.englishtutor.data.Opening
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.RequestInfo
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.Situation
import io.github.jithinspace.englishtutor.data.SummaryStatus
import io.github.jithinspace.englishtutor.data.TopicChange
import io.github.jithinspace.englishtutor.data.TurnResult
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.TutorRepository
import io.github.jithinspace.englishtutor.data.auth.AccountRepository
import io.github.jithinspace.englishtutor.data.auth.InviteRedeemer
import io.github.jithinspace.englishtutor.data.auth.JoinResult
import io.github.jithinspace.englishtutor.data.consent.ConsentRepository
import io.github.jithinspace.englishtutor.data.consent.KeepItem
import io.github.jithinspace.englishtutor.data.consent.Keeps
import io.github.jithinspace.englishtutor.data.consent.OnboardingStatus
import io.github.jithinspace.englishtutor.data.consent.WhoSees
import io.github.jithinspace.englishtutor.data.feedback.FeedbackKind
import io.github.jithinspace.englishtutor.data.feedback.FeedbackRepository
import io.github.jithinspace.englishtutor.data.feedback.FeedbackResult
import io.github.jithinspace.englishtutor.data.feedback.FeedbackTopic
import io.github.jithinspace.englishtutor.data.focus.FocusRepository
import io.github.jithinspace.englishtutor.data.focus.focusAreasOf
import io.github.jithinspace.englishtutor.data.profile.NameHeard
import io.github.jithinspace.englishtutor.data.profile.NameVoice
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.data.profile.ProfileRepository
import io.github.jithinspace.englishtutor.data.settings.EarlyReplies
import io.github.jithinspace.englishtutor.data.settings.LilySpeaks
import io.github.jithinspace.englishtutor.data.settings.ServerSettings
import io.github.jithinspace.englishtutor.data.settings.SessionLength
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import io.github.jithinspace.englishtutor.data.settings.TokenCipher
import io.github.jithinspace.englishtutor.data.summary.SummarySource
import io.github.jithinspace.englishtutor.data.topic.MAX_RECENT_TOPICS
import io.github.jithinspace.englishtutor.data.topic.RecentTopics
import io.github.jithinspace.englishtutor.data.topic.cleanTopic
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.io.File

class FakeTutorRepository : TutorRepository {
    val startResults = ArrayDeque<Outcome<SessionStart>>()
    val turnResults = ArrayDeque<Outcome<TurnResult>>()
    val endResults = ArrayDeque<Outcome<SessionSummary>>()
    val sentFiles = mutableListOf<File>()
    val sentKeys = mutableListOf<String>()

    /** When set, [sendTurn] waits for it, so a test can end the session while a reply is pending. */
    var turnGate: CompletableDeferred<Unit>? = null
    var statsResult: Outcome<PracticeStats> = Outcome.Failure(TutorError.Network)

    /** The topic asked for in each [startSession] call, in order (null: the tutor picks). */
    val startTopics = mutableListOf<String?>()

    /** The length asked for in each [startSession] call, in order (null: no time limit). */
    val startMinutes = mutableListOf<Int?>()

    /** The suggestion id sent in each [startSession] call, in order (null: none). */
    val startSuggestionIds = mutableListOf<String?>()

    /** The earlier conversation continued in each [startSession] call, in order (null: none). */
    val startContinueIds = mutableListOf<String?>()

    /** When set, [startSession] waits for it: a slow start. */
    var startGate: CompletableDeferred<Unit>? = null

    var openingResult: Outcome<Opening> = Outcome.Failure(TutorError.Network)
    var planResult: Outcome<LearnerPlan> = Outcome.Failure(TutorError.Network)

    /** When set, [opening] waits for it: a slow server. */
    var openingGate: CompletableDeferred<Unit>? = null

    override suspend fun opening(): Outcome<Opening> {
        openingGate?.await()
        return openingResult
    }

    override suspend fun plan(): Outcome<LearnerPlan> = planResult

    var situationsResult: Outcome<List<Situation>> = Outcome.Success(emptyList())

    override suspend fun situations(): Outcome<List<Situation>> = situationsResult

    var tipResult: Outcome<Unit> = Outcome.Success(Unit)
    val tipsDismissed = mutableListOf<String>()
    val tipsPractised = mutableListOf<String>()

    override suspend fun dismissTip(kind: String): Outcome<Unit> {
        tipsDismissed += kind
        return tipResult
    }

    override suspend fun practiseTip(kind: String): Outcome<Unit> {
        tipsPractised += kind
        return tipResult
    }

    var extendResult: Outcome<Extension> = Outcome.Success(Extension(5.0, 5))
    val extended = mutableListOf<String>()

    override suspend fun extendSession(sessionId: String): Outcome<Extension> {
        extended += sessionId
        return extendResult
    }

    var conversationsResult: Outcome<ConversationPage> = Outcome.Success(ConversationPage(emptyList(), null))
    val conversationPagesAsked = mutableListOf<String?>()

    override suspend fun conversations(before: String?): Outcome<ConversationPage> {
        conversationPagesAsked += before
        return conversationsResult
    }

    var conversationResult: Outcome<ConversationDetail> = Outcome.Failure(TutorError.Network)

    override suspend fun conversation(id: String): Outcome<ConversationDetail> = conversationResult

    var deleteConversationResult: Outcome<Unit> = Outcome.Success(Unit)
    val deletedConversations = mutableListOf<String>()

    override suspend fun deleteConversation(id: String): Outcome<Unit> {
        deletedConversations += id
        return deleteConversationResult
    }

    var exportResult: Outcome<String> = Outcome.Failure(TutorError.Network)
    var eraseResult: Outcome<Unit> = Outcome.Failure(TutorError.Network)
    var erased = false

    override suspend fun exportData(): Outcome<String> = exportResult

    override suspend fun eraseAccount(): Outcome<Unit> {
        if (eraseResult is Outcome.Success) erased = true
        return eraseResult
    }

    override suspend fun startSession(
        topic: String?,
        minutes: Int?,
        suggestionId: String?,
        continueSessionId: String?,
    ): Outcome<SessionStart> {
        startContinueIds += continueSessionId
        startTopics += topic
        startMinutes += minutes
        startSuggestionIds += suggestionId
        startGate?.await()
        return startResults.removeFirst()
    }

    val topicResults = ArrayDeque<Outcome<TopicChange>>()
    val changedTopics = mutableListOf<String>()

    override suspend fun changeTopic(
        sessionId: String,
        topic: String,
    ): Outcome<TopicChange> {
        changedTopics += topic
        return topicResults.removeFirst()
    }

    override suspend fun sendTurn(
        sessionId: String,
        recording: File,
        idempotencyKey: String,
    ): Outcome<TurnResult> {
        sentFiles += recording
        sentKeys += idempotencyKey
        turnGate?.await()
        return turnResults.removeFirst()
    }

    /** Every first-sound report as (session id, turn id, milliseconds). */
    val firstSounds = mutableListOf<Triple<String, Int, Long>>()

    override suspend fun reportFirstSound(
        sessionId: String,
        turnId: Int,
        millis: Long,
    ) {
        firstSounds += Triple(sessionId, turnId, millis)
    }

    override suspend fun endSession(sessionId: String): Outcome<SessionSummary> = endResults.removeFirst()

    override suspend fun stats(): Outcome<PracticeStats> = statsResult
}

class FakeFeedbackRepository : FeedbackRepository {
    /** One entry per call of [submit], in order: session id, rating, text, kind. */
    val submitted = mutableListOf<List<Any?>>()

    /** The topics of each [submit] call, in order. */
    val submittedTopics = mutableListOf<List<FeedbackTopic>>()
    var result = FeedbackResult.Sent
    var flushes = 0
    private val waiting = MutableStateFlow(0)
    override val pending = waiting

    override suspend fun submit(
        sessionId: String?,
        rating: Int?,
        text: String,
        kind: FeedbackKind,
        topics: List<FeedbackTopic>,
    ): FeedbackResult {
        submitted += listOf(sessionId, rating, text, kind)
        submittedTopics += topics
        if (result == FeedbackResult.Saved) waiting.value += 1
        return result
    }

    override suspend fun flush() {
        flushes++
        waiting.value = 0
    }
}

class FakeSessionLength(
    var minutes: Int = SessionLength.DEFAULT_MINUTES,
) : SessionLength {
    override val selected: Flow<Int> get() = flowOf(minutes)

    override suspend fun current(): Int = minutes

    override suspend fun set(minutes: Int) {
        this.minutes = minutes
    }
}

class FakeNameVoice : NameVoice {
    var result = NameHeard.Played

    /** What was asked to be said, in order. */
    val heard = mutableListOf<String>()

    override suspend fun hear(sound: String): NameHeard {
        heard += sound
        return result
    }
}

class FakeConsentRepository : ConsentRepository {
    var status = OnboardingStatus(needsConsent = true, needsWelcome = true)
    var acceptResult: Outcome<Unit> = Outcome.Success(Unit)
    var keepsResult: Outcome<Keeps> = Outcome.Success(sampleKeeps())
    var accepts = 0

    /** The version of each saved choice, in order. */
    val acceptedVersions = mutableListOf<Int>()

    override suspend fun status(): OnboardingStatus = status

    override suspend fun keeps(): Outcome<Keeps> = keepsResult

    override suspend fun accept(version: Int): Outcome<Unit> {
        accepts++
        acceptedVersions += version
        return acceptResult
    }
}

class FakeProfileRepository : ProfileRepository {
    var loadResult: Outcome<Profile> = Outcome.Success(Profile())
    var saveError: TutorError? = null
    val saved = mutableListOf<Profile>()
    var loads = 0

    override suspend fun load(): Outcome<Profile> {
        loads++
        return loadResult
    }

    override suspend fun save(profile: Profile): Outcome<Profile> {
        saved += profile
        return saveError?.let { Outcome.Failure(it) } ?: Outcome.Success(profile)
    }

    var welcomeError: TutorError? = null

    /** The answered and skipped steps of each [finishWelcome] call. */
    val welcomes = mutableListOf<Pair<List<String>, List<String>>>()

    override suspend fun finishWelcome(
        answered: List<String>,
        skipped: List<String>,
    ): Outcome<Profile> {
        welcomes += answered to skipped
        return welcomeError?.let { Outcome.Failure(it) } ?: Outcome.Success(saved.lastOrNull() ?: Profile())
    }
}

class FakeLilySpeaks(
    initial: Boolean = true,
) : LilySpeaks {
    private val value = MutableStateFlow(initial)
    override val enabled: Flow<Boolean> = value

    override suspend fun isEnabled(): Boolean = value.value

    override suspend fun setEnabled(value: Boolean) {
        this.value.value = value
    }

    var hintShown = false

    override suspend fun muteHintShown(): Boolean = hintShown

    override suspend fun markMuteHintShown() {
        hintShown = true
    }
}

class FakeEarlyReplies(
    initial: Boolean = false,
) : EarlyReplies {
    private val value = MutableStateFlow(initial)
    override val enabled: Flow<Boolean> = value

    override suspend fun isEnabled(): Boolean = value.value

    override suspend fun setEnabled(value: Boolean) {
        this.value.value = value
    }
}

class FakeRecentTopics : RecentTopics {
    private val saved = MutableStateFlow<List<String>>(emptyList())
    override val topics = saved

    override suspend fun add(topic: String) {
        val clean = cleanTopic(topic)
        if (clean.isEmpty()) return
        saved.value =
            (listOf(clean) + saved.value.filterNot { it.equals(clean, ignoreCase = true) }).take(MAX_RECENT_TOPICS)
    }

    override suspend fun remove(topic: String) {
        saved.value = saved.value.filterNot { it == topic }
    }
}

class FakeInviteRedeemer : InviteRedeemer {
    var result: JoinResult = JoinResult.Joined("Meera", "Lily")

    /** Server address and code of each call, in order. */
    val calls = mutableListOf<Pair<String, String>>()

    /** When set, [redeem] waits for it, so a test can look at the "checking" state. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun redeem(
        serverUrl: String,
        code: String,
    ): JoinResult {
        calls += serverUrl to code
        gate?.await()
        return result
    }
}

class FakeAccountRepository(
    var name: String? = "Meera",
    var host: String? = "tutor.example.org",
) : AccountRepository {
    var serverTold = true
    var signOuts = 0

    override suspend fun displayName(): String? = name

    override suspend fun host(): String? = host

    override suspend fun signOut(): Boolean {
        signOuts++
        return serverTold
    }
}

class FakeFocusRepository : FocusRepository {
    private val saved = MutableStateFlow<List<FocusArea>>(emptyList())
    override val areas = saved

    override suspend fun replaceWith(summary: SessionSummary) {
        val next = focusAreasOf(summary)
        if (next.isNotEmpty()) saved.value = next
    }
}

class FakeRecorder(
    private val directory: File,
) : Recorder {
    override val level = MutableStateFlow(0f)
    var available = true
    var nextDurationMillis = 2_000L
    var isRecording = false
        private set
    private var count = 0

    override fun start(): Boolean {
        if (!available) return false
        isRecording = true
        return true
    }

    override suspend fun stop(): Recording? {
        if (!isRecording) return null
        isRecording = false
        val file = File(directory, "turn-${count++}.wav").apply { writeBytes(ByteArray(64)) }
        return Recording(file, nextDurationMillis)
    }

    override fun cancel() {
        isRecording = false
    }
}

class FakePlayer : Player {
    val played = mutableListOf<ReplyAudio>()

    override suspend fun play(
        audio: ReplyAudio,
        onStarted: () -> Unit,
    ) {
        played += audio
        onStarted()
    }
}

class FakeSettingsRepository(
    url: String? = null,
    token: String? = null,
) : SettingsRepository {
    private val url = MutableStateFlow(url)
    private val token = MutableStateFlow(token)
    var saveCount = 0
        private set
    private var name: String? = null

    override val isConfigured =
        combine(this.url, this.token) { savedUrl, savedToken ->
            savedUrl != null &&
                savedToken != null
        }

    override suspend fun serverSettings(): ServerSettings? {
        val savedUrl = url.value ?: return null
        val savedToken = token.value ?: return null
        return ServerSettings(savedUrl, savedToken)
    }

    override suspend fun serverUrl(): String? = url.value

    override suspend fun hasToken(): Boolean = token.value != null

    override suspend fun tokenHint(): String? = token.value?.takeLast(4)

    /** When true, [save] fails like a full or broken disk. */
    var failSave = false

    override suspend fun clearToken() {
        token.value = null
        name = null
    }

    override suspend fun displayName(): String? = name

    override suspend fun save(
        serverUrl: String,
        token: String?,
        displayName: String?,
    ) {
        if (failSave) throw java.io.IOException("disk full")
        saveCount++
        url.value = serverUrl
        if (token != null) this.token.value = token
        if (displayName != null) name = displayName
    }

    fun savedToken(): String? = token.value
}

/** Reversible stand-in for the Android Keystore cipher. */
class FakeTokenCipher : TokenCipher {
    override fun encrypt(plaintext: String): String = "enc:" + plaintext.reversed()

    override fun decrypt(ciphertext: String): String? = ciphertext.removePrefix("enc:").reversed()
}

class FakeConnectionChecker(
    var result: ConnectionResult = ConnectionResult.Connected,
) : ConnectionChecker {
    val checked = mutableListOf<ServerSettings>()

    override suspend fun check(settings: ServerSettings): ConnectionResult {
        checked += settings
        return result
    }
}

/** Compresses nothing by default, so repository tests send the WAV; set [result] to test the upload. */
class FakeAudioCompressor(
    var result: CompressedAudio? = null,
) : AudioCompressor {
    override suspend fun compress(wav: File): CompressedAudio? = result
}

object FixedRequestInfo : RequestInfo {
    override fun deviceModel() = "Test Phone"

    override fun appVersion() = "1.2.3"

    override fun networkType() = "wifi"
}

/**
 * Ending a talk in the background for the view model tests: the talk's end result is taken from the repository's
 * `endResults` as before, then handed over through [statuses] (extra scripted answers first) like the real server.
 */
class FakeSummarySource(
    private val repository: FakeTutorRepository,
) : SummarySource {
    var ready: SessionSummary? = null
    val statuses = ArrayDeque<Outcome<SummaryStatus>>()
    var retried = 0

    /** When set, the end call answers this at once (a lost 202 followed by 409, say), without taking an end result. */
    var endAnswer: Outcome<Unit>? = null

    /** When set, the retry call answers this (409: the summary is not failed). */
    var retryAnswer: Outcome<Unit> = Outcome.Success(Unit)

    override suspend fun endInBackground(sessionId: String): Outcome<Unit> =
        endAnswer ?: when (val result = repository.endResults.removeFirst()) {
            is Outcome.Success -> {
                ready = result.value
                Outcome.Success(Unit)
            }
            is Outcome.Failure -> Outcome.Failure(result.error)
        }

    override suspend fun status(sessionId: String): Outcome<SummaryStatus> =
        statuses.removeFirstOrNull() ?: Outcome.Success(SummaryStatus.Ready(checkNotNull(ready)))

    override suspend fun retry(sessionId: String): Outcome<Unit> {
        retried++
        return retryAnswer
    }
}

/** Notice 3 in short: two rows, two boxes. The real words come from the server. */
fun sampleKeeps(version: Int = 3) =
    Keeps(
        version = version,
        items =
            listOf(
                KeepItem("voice", "mic", "Your voice", "Turned into text, then deleted right away.", false),
                KeepItem("practice", "clock", "Your practice", "Days, times and minutes with {tutor}.", true),
            ),
        whoSees = listOf(WhoSees("Only you (and {tutor})", "Your voice and what you say.")),
        always = "Export or erase everything in Settings.",
    )
