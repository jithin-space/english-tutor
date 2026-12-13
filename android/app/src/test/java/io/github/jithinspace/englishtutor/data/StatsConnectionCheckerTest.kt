package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.RetrofitTutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.ServerSettings
import io.github.jithinspace.englishtutor.testing.FixedRequestInfo
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class StatsConnectionCheckerTest {
    private val server = MockWebServer()
    private lateinit var checker: StatsConnectionChecker
    private var online = true

    @Before
    fun setUp() {
        server.start()
        val client = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
        val factory = RetrofitTutorApiFactory(client, Json { ignoreUnknownKeys = true }, FixedRequestInfo)
        checker = StatsConnectionChecker(factory) { online }
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    private fun check(token: String = "tok") =
        runBlocking { checker.check(ServerSettings(server.url("/").toString(), token)) }

    @Test
    fun `a valid answer to the stats call means connected, sent with the bearer token`() {
        server.enqueue(
            MockResponse().setBody(
                """{"current_streak_days":0,"longest_streak_days":0,"practised_today":false,
                |"practice_days_last_7":0,"practice_days_last_30":0,"total_sessions":0,"last_7_days":[]}
                """.trimMargin(),
            ),
        )

        assertEquals(ConnectionResult.Connected, check("tok"))
        assertEquals("Bearer tok", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `401 and 403 mean the token was refused`() {
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(403))

        assertEquals(ConnectionResult.WrongToken, check())
        assertEquals(ConnectionResult.WrongToken, check())
    }

    @Test
    fun `404 or an answer that is not our JSON means the address is wrong`() {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setBody("<html>Welcome to nginx</html>"))

        assertEquals(ConnectionResult.WrongAddress, check())
        assertEquals(ConnectionResult.WrongAddress, check())
    }

    @Test
    fun `other HTTP errors carry the code`() {
        server.enqueue(MockResponse().setResponseCode(500))

        assertEquals(ConnectionResult.ServerError(500), check())
    }

    @Test
    fun `a server that never answers times out`() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        assertEquals(ConnectionResult.Timeout, check())
    }

    @Test
    fun `a server that is down while the phone is online means wrong address`() {
        server.shutdown()

        assertEquals(ConnectionResult.WrongAddress, check())
    }

    @Test
    fun `a failed connection while the phone is offline means no network`() {
        online = false
        server.shutdown()

        assertEquals(ConnectionResult.NoNetwork, check())
    }

    @Test
    fun `a TLS failure while online means wrong address`() {
        // Plain HTTP answers an HTTPS client with garbage, which fails the TLS handshake.
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val httpsUrl =
            server
                .url("/")
                .newBuilder()
                .scheme("https")
                .build()
                .toString()

        val result = runBlocking { checker.check(ServerSettings(httpsUrl, "tok")) }

        assertEquals(ConnectionResult.WrongAddress, result)
    }
}
