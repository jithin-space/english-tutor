package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.ServerSettings
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject

/** What a connection test found, in terms the Settings screen can explain in plain words. */
sealed interface ConnectionResult {
    data object Connected : ConnectionResult

    /** The host does not exist or does not look like our server (DNS failure, 404). */
    data object WrongAddress : ConnectionResult

    /** The server answered but refused the token (401 or 403). */
    data object WrongToken : ConnectionResult

    data object NoNetwork : ConnectionResult

    data object Timeout : ConnectionResult

    data class ServerError(
        val code: Int,
    ) : ConnectionResult
}

/** Checks a server address and token without saving them. */
interface ConnectionChecker {
    suspend fun check(settings: ServerSettings): ConnectionResult
}

/**
 * Calls GET /stats, the cheapest call that needs the token. GET /health is open (no token),
 * so it cannot tell a wrong token from a right one.
 */
class StatsConnectionChecker
    @Inject
    constructor(
        private val apiFactory: TutorApiFactory,
    ) : ConnectionChecker {
        override suspend fun check(settings: ServerSettings): ConnectionResult =
            try {
                withTimeout(TIMEOUT_MS) { apiFactory.create(settings).stats() }
                ConnectionResult.Connected
            } catch (e: HttpException) {
                when (e.code()) {
                    HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> ConnectionResult.WrongToken
                    HTTP_NOT_FOUND -> ConnectionResult.WrongAddress
                    else -> ConnectionResult.ServerError(e.code())
                }
            } catch (_: TimeoutCancellationException) {
                ConnectionResult.Timeout
            } catch (_: SocketTimeoutException) {
                ConnectionResult.Timeout
            } catch (_: UnknownHostException) {
                ConnectionResult.WrongAddress
            } catch (_: IOException) {
                ConnectionResult.NoNetwork
            } catch (_: kotlinx.serialization.SerializationException) {
                // A 200 that is not our JSON: most likely some other web server lives at this address.
                ConnectionResult.WrongAddress
            }

        private companion object {
            const val TIMEOUT_MS = 8_000L
            const val HTTP_UNAUTHORIZED = 401
            const val HTTP_FORBIDDEN = 403
            const val HTTP_NOT_FOUND = 404
        }
    }
