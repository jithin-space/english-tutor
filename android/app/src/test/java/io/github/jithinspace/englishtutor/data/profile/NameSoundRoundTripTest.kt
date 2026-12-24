package io.github.jithinspace.englishtutor.data.profile

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorNameHolder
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

/** `name_sound` (#278) comes back with `GET /me` and goes out with every `PUT /me` (the server clears the rest). */
class NameSoundRoundTripTest {
    private val server = MockWebServer()
    private lateinit var repository: DefaultProfileRepository

    @Before
    fun setUp() {
        server.start()
        val settings = FakeSettingsRepository(url = server.url("/api/").toString(), token = "test-token")
        val factory = RetrofitTutorApiFactory(OkHttpClient(), Json { ignoreUnknownKeys = true }, FixedRequestInfo)
        repository = DefaultProfileRepository(settings, factory, TutorNameHolder())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun profileJson(sound: String) =
        MockResponse()
            .setHeader("Content-Type", "application/json")
            .setBody("""{"user_id":1,"display_name":"Jithin","interests":[],"name_sound":$sound}""")

    @Test
    fun `GET me brings the saved sound`() =
        runTest {
            server.enqueue(profileJson("\"Ji-thin\""))

            val profile = (repository.load() as Outcome.Success).value

            assertEquals("Ji-thin", profile.nameSound)
        }

    @Test
    fun `PUT me sends the sound back, and leaves it out when there is none`() =
        runTest {
            server.enqueue(profileJson("\"Ji-thin\""))
            server.enqueue(profileJson("null"))

            repository.save(Profile(displayName = "Jithin", nameSound = " Ji-thin "))
            repository.save(Profile(displayName = "Jithin"))

            val first = server.takeRequest()
            val second = server.takeRequest()
            assertEquals("PUT", first.method)
            assertTrue(first.body.readUtf8().contains(""""name_sound":"Ji-thin""""))
            assertFalse(second.body.readUtf8().contains("name_sound"))
        }
}
