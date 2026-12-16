package io.github.jithinspace.englishtutor.data.auth

import io.github.jithinspace.englishtutor.data.NetworkState
import io.github.jithinspace.englishtutor.data.api.RetrofitTutorApiFactory
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FixedRequestInfo
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class ApiInviteRedeemerTest {
    private val server = MockWebServer()
    private val settings = FakeSettingsRepository()
    private var online = true
    private lateinit var redeemer: ApiInviteRedeemer
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server.start()
        baseUrl = server.url("/api/").toString()
        val json = Json { ignoreUnknownKeys = true }
        val client = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
        redeemer =
            ApiInviteRedeemer(
                RetrofitTutorApiFactory(client, json, FixedRequestInfo),
                settings,
                FixedRequestInfo,
                NetworkState { online },
                json,
            )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun json(
        body: String,
        code: Int = 200,
    ) = MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private fun failure(
        code: Int,
        body: String,
    ): JoinProblem {
        server.enqueue(json(body, code))
        return (redeemNow() as JoinResult.Failed).problem
    }

    private fun redeemNow(): JoinResult = runBlocking { redeemer.redeem(baseUrl, "ABCD-EFGH") }

    @Test
    fun `a good code saves the address and the token and returns the names`() =
        // Real time, not the test clock: the redeemer's own timeout would fire at once on virtual time.
        runBlocking {
            server.enqueue(json("""{"token":"tok-123","user_id":2,"display_name":"Meera","tutor_name":"Lily"}"""))

            val result = redeemer.redeem(baseUrl, "ABCD-EFGH")

            assertEquals(JoinResult.Joined("Meera", "Lily"), result)
            assertEquals("tok-123", settings.savedToken())
            assertEquals("Meera", settings.displayName())
            val request = server.takeRequest()
            assertEquals("/api/auth/redeem", request.path)
            assertNull("no token is sent before the phone has one", request.getHeader("Authorization"))
            assertTrue(request.body.readUtf8().contains(""""code":"ABCD-EFGH""""))
        }

    @Test
    fun `each server answer maps to its own problem and nothing is saved`() {
        assertEquals(JoinProblem.WrongCode, failure(404, """{"detail":"no","code":"invite_invalid"}"""))
        assertEquals(JoinProblem.Expired, failure(410, """{"detail":"old","code":"invite_expired"}"""))
        assertEquals(JoinProblem.Disabled, failure(403, """{"detail":"off","code":"user_disabled"}"""))
        assertEquals(JoinProblem.TooManyTries, failure(429, """{"detail":"slow","code":"too_many_attempts"}"""))
        assertEquals(JoinProblem.WrongAddress, failure(404, "not json"))
        assertEquals(JoinProblem.Server(500), failure(500, "{}"))
        assertNull(settings.savedToken())
    }

    @Test
    fun `no answer is a wrong address, or no network when the phone is offline`() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertEquals(JoinResult.Failed(JoinProblem.WrongAddress), redeemNow())

        online = false
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertEquals(JoinResult.Failed(JoinProblem.Offline), redeemNow())
    }

    @Test
    fun `a used code whose token could not be saved says so`() {
        settings.failSave = true
        server.enqueue(json("""{"token":"tok-123","display_name":"Meera"}"""))

        assertEquals(JoinResult.Failed(JoinProblem.CouldNotSave), redeemNow())
    }
}
