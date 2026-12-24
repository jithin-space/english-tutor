package io.github.jithinspace.englishtutor.data.guide

import kotlinx.serialization.Serializable
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/** The spoken guide for the onboarding pages (#279): public, fixed texts, nothing from the learner is sent. */
interface GuideApi {
    /** The audio (audio/mpeg) of one page's line; 404 for an unknown key, 503 when the voice is down. */
    @GET("guide/{key}")
    suspend fun clip(
        @Path("key") key: String,
    ): ResponseBody

    /** The consent title and lines exactly as shown, read with the closing line added by the server. */
    @POST("guide/consent")
    suspend fun consent(
        @Body body: GuideConsentDto,
    ): ResponseBody
}

@Serializable
data class GuideConsentDto(
    val text: String,
    /** True: the server adds "If you agree, tick both boxes…" after [text]; false for a single opened line. */
    val closing: Boolean,
)
