package io.github.jithinspace.englishtutor.data.consent

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.api.RetrofitTutorApiFactory
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FixedRequestInfo
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ConsentRepositoryTest {
    private val server = MockWebServer()
    private lateinit var repository: DefaultConsentRepository

    @Before
    fun setUp() {
        server.start()
        val settings = FakeSettingsRepository(url = server.url("/api/").toString(), token = "test-token")
        val factory = RetrofitTutorApiFactory(OkHttpClient(), Json { ignoreUnknownKeys = true }, FixedRequestInfo)
        repository = DefaultConsentRepository(settings, factory)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `a learner with no consent saved needs it`() =
        runTest {
            server.enqueue(profile("null"))

            assertTrue(repository.needsConsent())
        }

    @Test
    fun `a learner who agreed, and the owner, do not need it`() =
        runTest {
            server.enqueue(profile("1"))
            server.enqueue(profile("0"))

            assertFalse(repository.needsConsent())
            assertFalse(repository.needsConsent())
        }

    @Test
    fun `a failed check does not block the learner`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(500))

            assertFalse(repository.needsConsent())
        }

    @Test
    fun `accepting posts the notice version and the 18 or older tick`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(204))

            val result = repository.accept()

            assertEquals(Outcome.Success(Unit), result)
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/api/me/consent", request.path)
            assertEquals("Bearer test-token", request.getHeader("Authorization"))
            assertEquals("""{"version":$NOTICE_VERSION,"adult_confirmed":true}""", request.body.readUtf8())
        }

    @Test
    fun `a failed save is a failure the page can show`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(500))

            val result = repository.accept() as Outcome.Failure

            assertEquals(TutorError.Server(500, null), result.error)
        }

    private fun profile(consentVersion: String) =
        MockResponse()
            .setHeader("Content-Type", "application/json")
            .setBody("""{"user_id":1,"display_name":"Asha","interests":[],"consent_version":$consentVersion}""")
}
