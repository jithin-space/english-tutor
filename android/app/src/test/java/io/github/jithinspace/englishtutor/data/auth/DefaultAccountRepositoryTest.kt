package io.github.jithinspace.englishtutor.data.auth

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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class DefaultAccountRepositoryTest {
    private val server = MockWebServer()
    private lateinit var settings: FakeSettingsRepository
    private lateinit var account: DefaultAccountRepository

    @Before
    fun setUp() {
        server.start()
        settings = FakeSettingsRepository(url = server.url("/api/").toString(), token = "tok-123")
        val client = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
        account =
            DefaultAccountRepository(
                settings,
                RetrofitTutorApiFactory(client, Json { ignoreUnknownKeys = true }, FixedRequestInfo),
            )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `signing out tells the server with this phone's token and removes it here`() =
        runBlocking {
            settings.save(settings.serverUrl().orEmpty(), null, "Meera")
            server.enqueue(MockResponse().setResponseCode(204))

            val told = account.signOut()

            assertTrue(told)
            val request = server.takeRequest()
            assertEquals("/api/auth/logout", request.path)
            assertEquals("Bearer tok-123", request.getHeader("Authorization"))
            assertNull(settings.savedToken())
        }

    @Test
    fun `a pasted token is only forgotten here and never revoked on the server`() =
        runBlocking {
            val told = account.signOut()

            assertFalse(told)
            assertEquals(0, server.requestCount)
            assertNull(settings.savedToken())
        }

    @Test
    fun `signing out works when the server cannot be reached`() =
        runBlocking {
            settings.save(settings.serverUrl().orEmpty(), null, "Meera")
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

            val told = account.signOut()

            assertFalse(told)
            assertNull(settings.savedToken())
        }

    @Test
    fun `the name and the host are read from the saved settings`() =
        runBlocking {
            settings.save(settings.serverUrl().orEmpty(), null, "Meera")

            assertEquals("Meera", account.displayName())
            assertEquals(server.hostName, account.host())
        }
}
