package io.github.jithinspace.englishtutor.data.auth

import io.github.jithinspace.englishtutor.data.NetworkState
import io.github.jithinspace.englishtutor.data.RequestInfo
import io.github.jithinspace.englishtutor.data.api.RedeemDto
import io.github.jithinspace.englishtutor.data.api.RedeemRequestDto
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject

/** Why joining with an invite code failed, in terms the Connect screen can explain. */
sealed interface JoinProblem {
    data object WrongCode : JoinProblem

    data object Expired : JoinProblem

    /** The person's account was switched off. */
    data object Disabled : JoinProblem

    data object TooManyTries : JoinProblem

    /** The phone itself is offline. */
    data object Offline : JoinProblem

    /** Nothing answers as the tutor server at that address. */
    data object WrongAddress : JoinProblem

    data object Timeout : JoinProblem

    /** The code was accepted, but this phone could not keep the token. The code is used up. */
    data object CouldNotSave : JoinProblem

    data class Server(
        val code: Int,
    ) : JoinProblem
}

sealed interface JoinResult {
    /** The phone has its own token now, saved with the server address. */
    data class Joined(
        val displayName: String?,
        val tutorName: String?,
    ) : JoinResult

    data class Failed(
        val problem: JoinProblem,
    ) : JoinResult
}

/** Turns a one-time invite code into this phone's own token (`POST /auth/redeem`) and saves it. */
interface InviteRedeemer {
    suspend fun redeem(
        serverUrl: String,
        code: String,
    ): JoinResult
}

class ApiInviteRedeemer
    @Inject
    constructor(
        private val apiFactory: TutorApiFactory,
        private val settings: SettingsRepository,
        private val info: RequestInfo,
        private val network: NetworkState,
        private val json: Json,
    ) : InviteRedeemer {
        override suspend fun redeem(
            serverUrl: String,
            code: String,
        ): JoinResult =
            try {
                val body = RedeemRequestDto(code = code, deviceName = info.deviceModel())
                val dto = withTimeout(TIMEOUT_MS) { apiFactory.createAnonymous(serverUrl).redeem(body) }
                saved(serverUrl, dto)
            } catch (e: HttpException) {
                JoinResult.Failed(problemOf(e))
            } catch (_: TimeoutCancellationException) {
                JoinResult.Failed(JoinProblem.Timeout)
            } catch (_: SocketTimeoutException) {
                JoinResult.Failed(JoinProblem.Timeout)
            } catch (_: IOException) {
                // DNS failure, refused connection, TLS error: "no server there", unless the phone is offline.
                JoinResult.Failed(if (network.isOnline()) JoinProblem.WrongAddress else JoinProblem.Offline)
            } catch (_: SerializationException) {
                JoinResult.Failed(JoinProblem.WrongAddress) // a web server that is not ours
            }

        private suspend fun saved(
            serverUrl: String,
            dto: RedeemDto,
        ): JoinResult =
            try {
                settings.save(serverUrl, dto.token, dto.displayName)
                JoinResult.Joined(dto.displayName, dto.tutorName)
            } catch (_: IOException) {
                JoinResult.Failed(JoinProblem.CouldNotSave)
            }

        private fun problemOf(e: HttpException): JoinProblem {
            val code =
                e
                    .response()
                    ?.errorBody()
                    ?.string()
                    ?.let(::codeOf)
            return when {
                code == "invite_invalid" -> JoinProblem.WrongCode
                code == "invite_expired" || e.code() == HTTP_GONE -> JoinProblem.Expired
                code == "user_disabled" -> JoinProblem.Disabled
                code == "too_many_attempts" || e.code() == HTTP_TOO_MANY -> JoinProblem.TooManyTries
                e.code() == HTTP_NOT_FOUND -> JoinProblem.WrongAddress
                else -> JoinProblem.Server(e.code())
            }
        }

        /** The server's stable `code` field: {"detail": "...", "code": "invite_invalid"}. */
        private fun codeOf(body: String): String? =
            try {
                (json.parseToJsonElement(body).jsonObject["code"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }

        private companion object {
            const val TIMEOUT_MS = 12_000L
            const val HTTP_NOT_FOUND = 404
            const val HTTP_GONE = 410
            const val HTTP_TOO_MANY = 429
        }
    }
