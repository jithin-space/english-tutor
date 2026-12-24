package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.RetrofitTutorApiFactory
import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.testing.FakeAudioCompressor
import io.github.jithinspace.englishtutor.testing.FakeEarlyReplies
import io.github.jithinspace.englishtutor.testing.FakeFocusRepository
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FixedRequestInfo
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Export and erase against the server's GET /me/export and DELETE /me (#309). */
class EraseAccountTest {
    private val server = MockWebServer()
    private lateinit var settings: FakeSettingsRepository
    private lateinit var repository: DefaultTutorRepository

    @Before
    fun setUp() {
        server.start()
        val client = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
        settings = FakeSettingsRepository(url = server.url("/api/").toString(), token = "test-token")
        repository =
            DefaultTutorRepository(
                settings,
                RetrofitTutorApiFactory(client, Json { ignoreUnknownKeys = true }, FixedRequestInfo),
                FakeFocusRepository(),
                FakeAudioCompressor(),
                AuthState(),
                FakeEarlyReplies(),
            )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `the export is the text of GET me export`() {
        server.enqueue(MockResponse().setBody("""{"profile":{"display_name":"Asha"}}"""))

        val outcome = runBlocking { repository.exportData() }

        assertEquals("""{"profile":{"display_name":"Asha"}}""", (outcome as Outcome.Success).value)
        assertEquals("/api/me/export", server.takeRequest().path)
    }

    @Test
    fun `an erase that worked forgets the sign-in on this phone`() {
        server.enqueue(MockResponse().setResponseCode(204))

        val outcome = runBlocking { repository.eraseAccount() }

        assertEquals(Outcome.Success(Unit), outcome)
        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/me", request.path)
        assertNull(runBlocking { settings.serverSettings() })
    }

    @Test
    fun `an erase the server refused keeps the sign-in`() {
        server.enqueue(
            MockResponse().setResponseCode(409).setBody("""{"detail":"no","code":"owner_cannot_be_erased"}"""),
        )

        val outcome = runBlocking { repository.eraseAccount() }

        assertEquals(Outcome.Failure(TutorError.OwnerAccount), outcome)
        assertNotNull(runBlocking { settings.serverSettings() })
    }
}
