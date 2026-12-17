package io.github.jithinspace.englishtutor.data.api

import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/** The calls that need no token: they are how a phone gets one. */
interface AuthApi {
    @POST("auth/redeem")
    suspend fun redeem(
        @Body body: RedeemRequestDto,
    ): RedeemDto

    /** Ends this phone's token on the server (204). The token is passed by hand, so no signed-in client is needed. */
    @POST("auth/logout")
    suspend fun logout(
        @Header("Authorization") bearer: String,
    )
}
