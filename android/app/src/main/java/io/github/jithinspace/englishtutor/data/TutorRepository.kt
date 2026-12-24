package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.audio.AudioCompressor
import io.github.jithinspace.englishtutor.audio.CompressedAudio
import io.github.jithinspace.englishtutor.data.api.ConversationDetailDto
import io.github.jithinspace.englishtutor.data.api.ConversationDto
import io.github.jithinspace.englishtutor.data.api.ConversationListDto
import io.github.jithinspace.englishtutor.data.api.CorrectionDto
import io.github.jithinspace.englishtutor.data.api.FirstSoundDto
import io.github.jithinspace.englishtutor.data.api.OpeningDto
import io.github.jithinspace.englishtutor.data.api.PlanDto
import io.github.jithinspace.englishtutor.data.api.SessionEndDto
import io.github.jithinspace.englishtutor.data.api.SessionRequestDto
import io.github.jithinspace.englishtutor.data.api.SituationListDto
import io.github.jithinspace.englishtutor.data.api.StatsDto
import io.github.jithinspace.englishtutor.data.api.ToneTipDto
import io.github.jithinspace.englishtutor.data.api.TopicRequestDto
import io.github.jithinspace.englishtutor.data.api.TurnDto
import io.github.jithinspace.englishtutor.data.api.TutorApi
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.data.focus.FocusRepository
import io.github.jithinspace.englishtutor.data.settings.EarlyReplies
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.Base64
import javax.inject.Inject

/** The situation cards (role-plays) for the Change window. Its own interface keeps [TutorRepository] small. */
interface SituationSource {
    suspend fun situations(): Outcome<List<Situation>>
}

/** Past conversations (#304): the list, one conversation with its words, and delete. */
interface ConversationSource {
    suspend fun conversations(before: String? = null): Outcome<ConversationPage>

    suspend fun conversation(id: String): Outcome<ConversationDetail>

    /** Deletes the words of one conversation; the server refuses (404) while it still runs. */
    suspend fun deleteConversation(id: String): Outcome<Unit>
}

/** The answers to the wording tip (#265): "Not for me" and "Practise this". */
interface ToneTipSource {
    suspend fun dismissTip(kind: String): Outcome<Unit>

    suspend fun practiseTip(kind: String): Outcome<Unit>
}

/** "5 more minutes" once the time is up (#188). */
data class Extension(
    val minutesLeft: Double,
    val extensionMinutes: Int,
)

interface SessionExtension {
    suspend fun extendSession(sessionId: String): Outcome<Extension>
}

interface TutorRepository :
    SituationSource,
    ConversationSource,
    SessionExtension,
    ToneTipSource {
    /** Starts a session on [topic] (the learner's own), or on one the tutor picks when it is null. */
    suspend fun startSession(
        topic: String? = null,
        minutes: Int? = null,
        suggestionId: String? = null,
    ): Outcome<SessionStart>

    /** What Lily suggests now. Read only: no session starts and no turn is counted. */
    suspend fun opening(): Outcome<Opening>

    /** Lily's plan, read only. */
    suspend fun plan(): Outcome<LearnerPlan>

    /**
     * Sends one recorded turn, a 16 kHz mono WAV file (compressed first when that works). Use the same
     * [idempotencyKey] for every retry of one spoken turn, and a new one for the next turn: the server
     * then answers a repeated request from its saved turn instead of doing the work twice.
     */
    suspend fun sendTurn(
        sessionId: String,
        recording: File,
        idempotencyKey: String,
    ): Outcome<TurnResult>

    /**
     * Tells the server how long the learner waited for the first sound of a reply (README, "First sound").
     * Never fails and never throws: a value that cannot be sent is dropped.
     */
    suspend fun reportFirstSound(
        sessionId: String,
        turnId: Int,
        millis: Long,
    )

    /** "Another topic": moves a running session to [topic]; the tutor answers with one line. */
    suspend fun changeTopic(
        sessionId: String,
        topic: String,
    ): Outcome<TopicChange>

    suspend fun endSession(sessionId: String): Outcome<SessionSummary>

    suspend fun stats(): Outcome<PracticeStats>

    /** Everything the server keeps about this learner, as the JSON text of GET /me/export. */
    suspend fun exportData(): Outcome<String>

    /**
     * Deletes the learner and everything of theirs on the server (DELETE /me), then forgets this phone's sign-in and
     * saved answers. When the server cannot be reached or refuses, nothing is deleted and nothing is forgotten.
     */
    suspend fun eraseAccount(): Outcome<Unit>
}

class DefaultTutorRepository
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
        private val focus: FocusRepository,
        private val compressor: AudioCompressor,
        private val authState: AuthState,
        private val earlyReplies: EarlyReplies,
    ) : TutorRepository {
        private val errorJson = Json { ignoreUnknownKeys = true }
        private val readerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val turnStream =
            TurnStream(errorJson, readerScope) { code -> codedError(code) ?: TutorError.Server(0, null) }

        override suspend fun startSession(
            topic: String?,
            minutes: Int?,
            suggestionId: String?,
        ): Outcome<SessionStart> =
            call { api ->
                val dto = api.startSession(sessionRequest(topic, minutes, suggestionId))
                val audio = decodeAudio(dto.audioBase64, dto.audioFormat)
                SessionStart(
                    dto.sessionId,
                    dto.greeting,
                    audio,
                    dto.topic,
                    dto.tutorName,
                    dto.minutes,
                    dto.suggestionAccepted,
                )
            }

        override suspend fun dismissTip(kind: String): Outcome<Unit> = call { api -> api.dismissTip(kind) }

        override suspend fun practiseTip(kind: String): Outcome<Unit> = call { api -> api.practiseTip(kind) }

        override suspend fun extendSession(sessionId: String): Outcome<Extension> =
            call { api ->
                val dto = api.extendSession(sessionId)
                Extension(dto.minutesLeft, dto.extensionMinutes)
            }

        override suspend fun opening(): Outcome<Opening> = call { api -> api.opening().toModel() }

        override suspend fun plan(): Outcome<LearnerPlan> = call { api -> api.plan().toModel() }

        override suspend fun situations(): Outcome<List<Situation>> = call { api -> api.situations().toModels() }

        override suspend fun conversations(before: String?): Outcome<ConversationPage> =
            call { api -> api.conversations(CONVERSATION_PAGE, before).toModel() }

        override suspend fun conversation(id: String): Outcome<ConversationDetail> =
            call { api -> api.conversation(id).toModel() }

        override suspend fun deleteConversation(id: String): Outcome<Unit> = call { api -> api.deleteConversation(id) }

        override suspend fun sendTurn(
            sessionId: String,
            recording: File,
            idempotencyKey: String,
        ): Outcome<TurnResult> {
            // A smaller upload is much faster on a slow network. If compressing fails, the WAV is sent as before.
            val compressed = compressor.compress(recording)
            try {
                val first = attempt(sessionId, idempotencyKey, audioPart(recording, compressed))
                // Safety net: if the server cannot read the compressed file, send the WAV once before giving up.
                val unreadable = first is Outcome.Failure && first.error == TutorError.AudioUnreadable
                return if (unreadable && compressed != null) {
                    attempt(sessionId, idempotencyKey, audioPart(recording, null))
                } else {
                    first
                }
            } finally {
                compressed?.file?.delete()
            }
        }

        override suspend fun reportFirstSound(
            sessionId: String,
            turnId: Int,
            millis: Long,
        ) {
            val body = FirstSoundDto(millis)
            var result = call { api -> api.firstSound(sessionId, turnId, body) }
            // A streamed turn's metric is saved when its stream ends, which can be several seconds after the first
            // sound: try again a few times, waiting longer each time.
            for (attempt in 0 until FIRST_SOUND_RETRIES) {
                val failure = result as? Outcome.Failure
                if (failure?.error != TutorError.SessionGone) break
                delay(FIRST_SOUND_RETRY_MS shl attempt)
                result = call { api -> api.firstSound(sessionId, turnId, body) }
            }
        }

        private suspend fun attempt(
            sessionId: String,
            idempotencyKey: String,
            audio: MultipartBody.Part,
        ): Outcome<TurnResult> =
            call { api ->
                val early = earlyReplies.isEnabled()
                val response =
                    api.streamTurn(
                        sessionId,
                        idempotencyKey,
                        audio,
                        early = true.takeIf { early },
                        heard = "1".takeIf { early },
                    )
                val body = response.body()
                when {
                    !response.isSuccessful || body == null -> throw HttpException(response)
                    turnStream.isStream(body) -> turnStream.open(body)
                    else -> body.use { wholeTurn(errorJson.decodeFromString<TurnDto>(it.string())) }
                }
            }

        private suspend fun wholeTurn(dto: TurnDto): TurnResult {
            val audio = decodeAudio(dto.audioBase64, dto.audioFormat)
            return TurnResult(
                transcript = dto.transcript,
                reply = dto.reply,
                corrections = dto.corrections.map(CorrectionDto::toModel),
                audio = audio,
                turnId = dto.turnId,
                chunks = audio?.let { flowOf(it) },
                endSession = dto.endSession,
                action = LilyAction.parse(dto.action),
                topic = dto.topic,
            )
        }

        private fun audioPart(
            wav: File,
            compressed: CompressedAudio?,
        ): MultipartBody.Part =
            if (compressed != null) {
                MultipartBody.Part.createFormData(
                    "audio",
                    "turn.m4a",
                    compressed.file.asRequestBody(compressed.mediaType.toMediaType()),
                )
            } else {
                MultipartBody.Part.createFormData("audio", "turn.wav", wav.asRequestBody(WAV_MEDIA_TYPE))
            }

        override suspend fun changeTopic(
            sessionId: String,
            topic: String,
        ): Outcome<TopicChange> =
            call { api ->
                val dto = api.changeTopic(sessionId, TopicRequestDto(topic))
                TopicChange(dto.topic, dto.reply, decodeAudio(dto.audioBase64, dto.audioFormat))
            }

        override suspend fun endSession(sessionId: String): Outcome<SessionSummary> =
            call { api -> api.endSession(sessionId).toModel() }.also { outcome ->
                if (outcome is Outcome.Success) focus.replaceWith(outcome.value)
            }

        override suspend fun stats(): Outcome<PracticeStats> = call { api -> api.stats().toModel() }

        override suspend fun exportData(): Outcome<String> = call { api -> api.exportData().use { it.string() } }

        override suspend fun eraseAccount(): Outcome<Unit> {
            val outcome = call { api -> api.eraseMe() }
            if (outcome is Outcome.Success) settings.clearToken()
            return outcome
        }

        private suspend fun <T> call(block: suspend (TutorApi) -> T): Outcome<T> {
            val current = settings.serverSettings() ?: return Outcome.Failure(TutorError.NotConfigured)
            return try {
                Outcome.Success(block(apiFactory.create(current)))
            } catch (e: HttpException) {
                // Not after the learner signed out themselves: that token is gone from the phone already.
                if (e.code() == HTTP_UNAUTHORIZED && settings.serverSettings()?.token == current.token) {
                    authState.onTokenRefused()
                }
                val error = httpError(e)
                if (error == TutorError.ConsentRequired) authState.onConsentRequired()
                Outcome.Failure(error)
            } catch (_: SocketTimeoutException) {
                Outcome.Failure(TutorError.Timeout)
            } catch (_: IOException) {
                Outcome.Failure(TutorError.Network)
            } catch (_: SerializationException) {
                Outcome.Failure(TutorError.Server(code = 0, detail = null))
            }
        }

        private fun httpError(e: HttpException): TutorError {
            val body = e.response()?.errorBody()?.string()
            val detail = body?.let { parseField(it, "detail") }
            val code = body?.let { parseField(it, "code") }
            codedError(code)?.let { return it }
            return when (e.code()) {
                HTTP_UNAUTHORIZED -> TutorError.Unauthorized
                HTTP_NOT_FOUND, HTTP_CONFLICT -> TutorError.SessionGone
                HTTP_TOO_LARGE -> TutorError.RecordingTooLong
                HTTP_UNSUPPORTED_MEDIA -> TutorError.InvalidAudio
                HTTP_UNPROCESSABLE -> TutorError.NoSpeech(detail)
                HTTP_UNAVAILABLE -> TutorError.Unavailable(detail)
                else -> TutorError.Server(e.code(), detail)
            }
        }

        /** The server's stable `code` for a failed stage (see server/README.md, "Error codes"). */
        private fun codedError(code: String?): TutorError? =
            when (code) {
                "audio_unreadable" -> TutorError.AudioUnreadable
                "stt_failed" -> TutorError.SpeechRecognitionFailed
                "tutor_timeout" -> TutorError.TutorTimeout
                "tutor_unreachable" -> TutorError.TutorUnreachable
                "tutor_refused" -> TutorError.TutorDeclined
                "tutor_busy" -> TutorError.TutorBusy
                "server_misconfigured" -> TutorError.ServerMisconfigured
                "consent_required" -> TutorError.ConsentRequired
                "owner_cannot_be_erased" -> TutorError.OwnerAccount
                "session_too_long" -> TutorError.SessionTooLong
                "not_time_yet", "already_extended", "no_time_limit" -> TutorError.ExtendRefused
                else -> null
            }

        /** FastAPI errors look like {"detail": "...", "code": "..."}; validation errors have a list in detail. */
        private fun parseField(
            body: String,
            field: String,
        ): String? =
            try {
                (errorJson.parseToJsonElement(body).jsonObject[field] as? JsonPrimitive)
                    ?.takeIf { it.isString }
                    ?.content
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }

        private suspend fun decodeAudio(
            base64: String?,
            format: String?,
        ): ReplyAudio? {
            if (base64 == null || format == null) return null
            return withContext(Dispatchers.Default) {
                try {
                    ReplyAudio(Base64.getDecoder().decode(base64), format)
                } catch (_: IllegalArgumentException) {
                    null // the text reply is still useful without audio
                }
            }
        }

        private companion object {
            val WAV_MEDIA_TYPE = "audio/wav".toMediaType()
            const val HTTP_UNAUTHORIZED = 401
            const val HTTP_NOT_FOUND = 404
            const val HTTP_CONFLICT = 409
            const val HTTP_TOO_LARGE = 413
            const val HTTP_UNSUPPORTED_MEDIA = 415
            const val HTTP_UNPROCESSABLE = 422
            const val HTTP_UNAVAILABLE = 503
        }
    }

internal fun CorrectionDto.toModel() = Correction(original, corrected, explanation)

private fun SessionEndDto.toModel() =
    SessionSummary(
        summary = summary,
        strengths = strengths,
        errors = errors.map { ErrorNote(patternLabel(it.pattern), it.example, it.fix) },
        focusNext = focusNext,
        focusTitles = focusTitles,
        learnerWords = learnerWords,
        tutorWords = tutorWords,
        learnerWordShare = learnerWordShare,
        currentStreakDays = currentStreakDays,
        practisedToday = practisedToday,
        toneTip = toneTip?.toModel(),
    )

/** A tip with no kind or no example cannot be answered or shown, so it is dropped. */
internal fun ToneTipDto.toModel(): ToneTip? =
    if (kind.isBlank() || title.isBlank() || example.isBlank()) {
        null
    } else {
        ToneTip(kind, title, why, insteadOf, example, note)
    }

private fun StatsDto.toModel() =
    PracticeStats(
        currentStreakDays = currentStreakDays,
        practisedToday = practisedToday,
        practiceDaysLast7 = practiceDaysLast7,
        minutesLast7 = minutesLast7,
        longestStreakDays = longestStreakDays,
        practiceDaysLast30 = practiceDaysLast30,
        totalSessions = totalSessions,
        thisWeek = SpeakingRates(ratesLast7.fillersPer100, ratesLast7.restartsPer100),
        lastWeek = SpeakingRates(ratesPrevious7.fillersPer100, ratesPrevious7.restartsPer100),
        last7Days =
            last7Days.mapNotNull { day ->
                try {
                    PracticeDay(LocalDate.parse(day.date), day.sessions, day.minutes)
                } catch (_: DateTimeParseException) {
                    null
                }
            },
    )

private const val FIRST_SOUND_RETRY_MS = 1_000L

// Waits of 1, 2, 4 and 8 seconds.
private const val FIRST_SOUND_RETRIES = 4

private fun sessionRequest(
    topic: String?,
    minutes: Int?,
    suggestionId: String?,
) = if (topic.isNullOrBlank()) {
    SessionRequestDto(topicMode = "tutor_pick", minutes = minutes, suggestionId = suggestionId)
} else {
    SessionRequestDto(topicMode = "free", topic = topic, minutes = minutes, suggestionId = suggestionId)
}

/** A suggestion with no title says nothing to the learner, so it is dropped and Home keeps its Start button. */
internal fun OpeningDto.toModel(): Opening {
    val shown = suggestion?.takeIf { it.id.isNotBlank() && it.title.isNotBlank() }
    val given =
        suggestions
            .filter { it.id.isNotBlank() && it.title.isNotBlank() }
            .map { Idea(it.id, it.title, it.why, it.icon, it.kind) }
            .take(MAX_IDEAS)
    // An older server sends only the one suggestion: it becomes the one idea.
    val old = shown?.let { Idea(it.id, it.title, it.why, icon = "", kind = if (it.recap != null) "resume" else "step") }
    return Opening(
        suggestion = shown?.let { Suggestion(it.id, it.type, it.title, it.why, it.recap) },
        note = note?.takeIf { it.isNotBlank() },
        ideas = given.ifEmpty { listOfNotNull(old) },
    )
}

private const val MAX_IDEAS = 3

/** Cards with no id or no title are dropped; an unknown icon key is kept for the screen to show neutrally. */
private const val CONVERSATION_PAGE = 20

internal fun ConversationListDto.toModel() =
    ConversationPage(
        conversations.filter { it.id.isNotBlank() }.map { it.toModel() },
        nextBefore?.takeIf { it.isNotBlank() },
    )

internal fun ConversationDto.toModel() =
    Conversation(
        id = id,
        title = title,
        startedAt = parseServerTime(startedAt),
        minutes = minutes.toFloat(),
        learnerShare = learnerShare,
        stoppedHalfway = stoppedHalfway,
        lastTutorLine = lastTutorLine?.takeIf { it.isNotBlank() },
        situationId = situationId,
    )

internal fun ConversationDetailDto.toModel() =
    ConversationDetail(
        ConversationDto(id, title, startedAt, minutes, learnerShare, stoppedHalfway, lastTutorLine, situationId)
            .toModel(),
        messages.filter { it.text.isNotBlank() }.map { ConversationMessage(it.role == "learner", it.text) },
    )

/** A time from the server, with or without a zone (a time without one is UTC); null when it cannot be read. */
internal fun parseServerTime(text: String): Instant? =
    try {
        OffsetDateTime.parse(text).toInstant()
    } catch (_: DateTimeParseException) {
        try {
            LocalDateTime.parse(text).toInstant(ZoneOffset.UTC)
        } catch (_: DateTimeParseException) {
            null
        }
    }

internal fun SituationListDto.toModels(): List<Situation> =
    situations
        .filter { it.id.isNotBlank() && it.title.isNotBlank() }
        .map { Situation(it.id, it.title, it.line, it.icon) }

private fun PlanDto.toModel() =
    LearnerPlan(
        focusSkill = focusSkill,
        steps = steps.map { PlanStep(it.id, it.title, it.why) },
        changeNote = changeNote?.takeIf { it.isNotBlank() },
    )
