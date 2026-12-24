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
    fun `a learner with no consent saved and no welcome needs both`() =
        runTest {
            server.enqueue(profile("null", "null"))

            assertEquals(OnboardingStatus(needsConsent = true, needsWelcome = true), repository.status())
        }

    @Test
    fun `a learner who agreed and was welcomed, and the owner, need nothing`() =
        runTest {
            server.enqueue(profile("1", "\"2026-12-23T01:00:00Z\""))
            server.enqueue(profile("0", "\"2026-12-23T01:00:00Z\""))

            assertEquals(OnboardingStatus(), repository.status())
            assertEquals(OnboardingStatus(), repository.status())
        }

    @Test
    fun `an agreed learner who has not seen the welcome flow needs only that`() =
        runTest {
            server.enqueue(profile("1", "null"))

            assertEquals(OnboardingStatus(needsConsent = false, needsWelcome = true), repository.status())
        }

    @Test
    fun `a failed check does not block the learner`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(500))

            assertEquals(OnboardingStatus(), repository.status())
        }

    @Test
    fun `accepting posts the version that was shown and the 18 or older tick`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(204))

            val result = repository.accept(3)

            assertEquals(Outcome.Success(Unit), result)
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/api/me/consent", request.path)
            assertEquals("Bearer test-token", request.getHeader("Authorization"))
            assertEquals("""{"version":3,"adult_confirmed":true}""", request.body.readUtf8())
        }

    @Test
    fun `a failed save is a failure the page can show`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(500))

            val result = repository.accept(3) as Outcome.Failure

            assertEquals(TutorError.Server(500, null), result.error)
        }

    @Test
    fun `keeps reads the server's words and the version they belong to`() =
        runTest {
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "application/json")
                    .setBody(
                        """{"version":3,"items":[""" +
                            """{"id":"voice","icon":"mic","title":"Your voice","text":"Deleted.","sees":"you"},""" +
                            """{"id":"practice","icon":"clock","title":"Your practice","text":"Days.",""" +
                            """"sees":"operator"}],"who_sees":[{"title":"Only you","text":"Voice."}],""" +
                            """"always":"Export or erase."}""",
                    ),
            )

            val keeps = (repository.keeps() as Outcome.Success).value

            assertEquals(3, keeps.version)
            assertEquals(listOf(false, true), keeps.items.map { it.operatorSees })
            assertEquals("Only you", keeps.whoSees.single().title)
            assertEquals("Export or erase.", keeps.always)
            assertEquals("/api/me/keeps", server.takeRequest().path)
        }

    @Test
    fun `an older server without the page answers 404 as a failure the page can tell apart`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(404))

            val result = repository.keeps() as Outcome.Failure

            assertEquals(TutorError.Server(404, null), result.error)
        }

    private fun profile(
        consentVersion: String,
        welcomedAt: String,
    ) = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody(
            """{"user_id":1,"display_name":"Asha","interests":[],"consent_version":$consentVersion,""" +
                """"welcomed_at":$welcomedAt}""",
        )
}
