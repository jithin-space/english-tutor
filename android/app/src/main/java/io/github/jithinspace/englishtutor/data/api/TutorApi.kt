package io.github.jithinspace.englishtutor.data.api

import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

/** The English Tutor server API (see server/README.md). Every call needs a bearer token. */
@Suppress("TooManyFunctions") // One function per server route; splitting them would only hide the list.
interface TutorApi {
    @GET("stats")
    suspend fun stats(): StatsDto

    /** What Lily would suggest now: read only, no session and no turn. 403 `consent_required` before consent. */
    @GET("opening")
    suspend fun opening(): OpeningDto

    /** The situation cards for role-play practice: the same list for everyone. */
    @GET("situations")
    suspend fun situations(): SituationListDto

    /** Past conversations, newest first; [before] is the `next_before` of the page before. */
    @GET("conversations")
    suspend fun conversations(
        @Query("limit") limit: Int,
        @Query("before") before: String? = null,
    ): ConversationListDto

    @GET("conversations/{id}")
    suspend fun conversation(
        @Path("id") id: String,
    ): ConversationDetailDto

    /** Deletes the words of one conversation (404 while it still runs); progress and the plan stay. */
    @DELETE("conversations/{id}")
    suspend fun deleteConversation(
        @Path("id") id: String,
    )

    /** Lily's plan, read only. */
    @GET("plan")
    suspend fun plan(): PlanDto

    /** "Not for me": stops this tip. 204. */
    @POST("tips/{kind}/dismiss")
    suspend fun dismissTip(
        @Path("kind") kind: String,
    )

    /** "Practise this": the plan gets a step of kind "tone" first. 204. */
    @POST("tips/{kind}/practise")
    suspend fun practiseTip(
        @Path("kind") kind: String,
    )

    /** Adds 5 minutes once, when the time is up. 409 codes: not_time_yet, already_extended, no_time_limit. */
    @POST("sessions/{sessionId}/extend")
    suspend fun extendSession(
        @Path("sessionId") sessionId: String,
    ): ExtendDto

    /** The one pattern to keep working on, or null (#203). */
    @GET("focus")
    suspend fun focus(): FocusOutDto

    /** Today's three words (#198): empty `words` means show nothing. */
    @GET("words/today")
    suspend fun wordsToday(): WordsTodayDto

    /** One line of Lily's voice outside a session (#300): 503 voice_unavailable, 429 daily_limit, 422 bad text. */
    @POST("speak")
    suspend fun speak(
        @Body body: SpeakDto,
    ): SpeakOutDto

    @POST("sessions")
    suspend fun startSession(
        @Body body: SessionRequestDto,
    ): SessionDto

    /**
     * One spoken turn, answered as NDJSON: the `turn` line first, then one `audio` line per sentence.
     * `@Streaming` keeps Retrofit from reading the whole body before returning, which would lose the gain.
     * With [early] true the server speaks the first sentence while the tutor is still writing (ADR 0005, phase 2).
     */
    @Streaming
    @Multipart
    @POST("sessions/{sessionId}/turns/stream")
    suspend fun streamTurn(
        @Path("sessionId") sessionId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Part audio: MultipartBody.Part,
        @Query("early") early: Boolean? = null,
        /** `1` asks the server to send a `heard` line with the learner's words first (#298). */
        @Header("X-Stream-Heard") heard: String? = null,
    ): Response<ResponseBody>

    /** Answers 204 with no body; 404 `turn_not_found` can mean the turn's metric is not saved yet. */
    @POST("sessions/{sessionId}/turns/{turnId}/first-sound")
    suspend fun firstSound(
        @Path("sessionId") sessionId: String,
        @Path("turnId") turnId: Int,
        @Body body: FirstSoundDto,
    )

    /** Feedback on one session; sending again for the same session replaces the first. */
    @POST("sessions/{sessionId}/feedback")
    suspend fun sessionFeedback(
        @Path("sessionId") sessionId: String,
        @Body body: FeedbackDto,
    )

    /** Feedback that is not about one session; needs some text. */
    @POST("feedback")
    suspend fun feedback(
        @Body body: FeedbackDto,
    )

    @GET("me")
    suspend fun profile(): ProfileDto

    /** Everything kept about the learner, as one JSON text (the consent page promises this). */
    @GET("me/export")
    suspend fun exportData(): ResponseBody

    /** 204 once the learner and all of theirs is deleted; the owner account answers 409 `owner_cannot_be_erased`. */
    @DELETE("me")
    suspend fun eraseMe()

    /** Replaces the whole profile: a field left out is cleared (display_name stays). */
    @PUT("me")
    suspend fun saveProfile(
        @Body body: ProfileDto,
    ): ProfileDto

    /** Says the name aloud ("Hear it"): 422 `name_not_speakable`, 429 `daily_limit`. Nothing is stored. */
    @POST("me/name/speak")
    suspend fun speakName(
        @Body body: NameSpeakInDto,
    ): NameSpeakOutDto

    /** Marks the welcome flow as done; the first time is kept. */
    @POST("me/welcome")
    suspend fun finishWelcome(
        @Body body: WelcomeDto,
    ): ProfileDto

    /** The ten kinds of data kept, who sees them, and the notice version these words belong to. */
    @GET("me/keeps")
    suspend fun keeps(): KeepsDto

    /** 204 once saved. Every route that processes words answers 403 `consent_required` until this is sent. */
    @POST("me/consent")
    suspend fun giveConsent(
        @Body body: ConsentDto,
    )

    @POST("sessions/{sessionId}/topic")
    suspend fun changeTopic(
        @Path("sessionId") sessionId: String,
        @Body body: TopicRequestDto,
    ): TopicChangeDto

    @POST("sessions/{sessionId}/end")
    suspend fun endSession(
        @Path("sessionId") sessionId: String,
    ): SessionEndDto

    /** Closes the talk at once (202) and prepares the summary in the background (#291). */
    @POST("sessions/{sessionId}/end")
    suspend fun endInBackground(
        @Path("sessionId") sessionId: String,
        @Query("background") background: Boolean = true,
    ): PendingDto

    @GET("sessions/{sessionId}/summary")
    suspend fun summaryStatus(
        @Path("sessionId") sessionId: String,
    ): SummaryStatusDto

    @POST("sessions/{sessionId}/summary/retry")
    suspend fun retrySummary(
        @Path("sessionId") sessionId: String,
    ): PendingDto
}
