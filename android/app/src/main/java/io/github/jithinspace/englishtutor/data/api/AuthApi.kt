package io.github.jithinspace.englishtutor.data.api

import retrofit2.http.Body
import retrofit2.http.POST

/** The calls that need no token: they are how a phone gets one. */
interface AuthApi {
    @POST("auth/redeem")
    suspend fun redeem(
        @Body body: RedeemRequestDto,
    ): RedeemDto
}
