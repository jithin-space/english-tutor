package io.github.jithinspace.englishtutor.data.api

import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path

/** The English Tutor server API (see server/README.md). Every call needs a bearer token. */
interface TutorApi {
    @GET("stats")
    suspend fun stats(): StatsDto

    @POST("sessions")
    suspend fun startSession(
        @Body body: SessionRequestDto,
    ): SessionDto

    @Multipart
    @POST("sessions/{sessionId}/turns")
    suspend fun takeTurn(
        @Path("sessionId") sessionId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Part audio: MultipartBody.Part,
    ): TurnDto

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

    /** Replaces the whole profile: a field left out is cleared (display_name stays). */
    @PUT("me")
    suspend fun saveProfile(
        @Body body: ProfileDto,
    ): ProfileDto

    /** The one call that needs no token: it is how a phone gets one. */
    @POST("auth/redeem")
    suspend fun redeem(
        @Body body: RedeemRequestDto,
    ): RedeemDto

    @POST("sessions/{sessionId}/topic")
    suspend fun changeTopic(
        @Path("sessionId") sessionId: String,
        @Body body: TopicRequestDto,
    ): TopicChangeDto

    @POST("sessions/{sessionId}/end")
    suspend fun endSession(
        @Path("sessionId") sessionId: String,
    ): SessionEndDto
}
