package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.RetrofitTutorApiFactory
import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.testing.FakeAudioCompressor
import io.github.jithinspace.englishtutor.testing.FakeEarlyReplies
import io.github.jithinspace.englishtutor.testing.FakeFocusRepository
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FixedRequestInfo
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** "{Tutor} picks the topic" is a surprise: topic_mode "random"; an older server that refuses it gets the old pick. */
class SurpriseTopicTest {
    private val server = MockWebServer()
    private lateinit var repository: DefaultTutorRepository

    @Before
    fun setUp() {
        server.start()
        val settings = FakeSettingsRepository(url = server.url("/api/").toString(), token = "test-token")
        repository =
            DefaultTutorRepository(
                settings,
                RetrofitTutorApiFactory(OkHttpClient(), Json { ignoreUnknownKeys = true }, FixedRequestInfo),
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

    private fun json(
        body: String,
        code: Int = 200,
    ) = MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test
    fun `a surprise topic asks for topic_mode random with the length`() =
        runTest {
            server.enqueue(json("""{"session_id":"abc","greeting":"Hi!","topic":"a surprise","minutes":5}"""))

            val result = repository.startSession(null, 5, SURPRISE_TOPIC) as Outcome.Success
            val body = server.takeRequest().body.readUtf8()

            assertEquals("abc", result.value.sessionId)
            assertTrue(body, body.contains(""""topic_mode":"random""""))
            assertTrue(body, body.contains(""""minutes":5"""))
            assertTrue(body, !body.contains("mode:random"))
        }

    @Test
    fun `a server that refuses random gets the tutor's pick instead`() =
        runTest {
            server.enqueue(json("""{"detail":"bad topic_mode"}""", code = 422))
            server.enqueue(json("""{"session_id":"def","greeting":"Hi!","minutes":5}"""))

            val result = repository.startSession(null, 5, SURPRISE_TOPIC) as Outcome.Success
            server.takeRequest()
            val second = server.takeRequest().body.readUtf8()

            assertEquals("def", result.value.sessionId)
            assertTrue(second, second.contains(""""topic_mode":"tutor_pick""""))
            assertEquals(2, server.requestCount)
        }
}
