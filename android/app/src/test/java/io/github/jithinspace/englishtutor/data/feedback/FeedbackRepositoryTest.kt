package io.github.jithinspace.englishtutor.data.feedback

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.jithinspace.englishtutor.data.api.RetrofitTutorApiFactory
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FixedRequestInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FeedbackRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun repository(
        scope: CoroutineScope,
        configured: Boolean = true,
    ): DataStoreFeedbackRepository {
        server.start()
        val url = server.url("/api/").toString()
        val settings = if (configured) FakeSettingsRepository(url, "test-token") else FakeSettingsRepository()
        return DataStoreFeedbackRepository(
            PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "feedback.preferences_pb") },
            settings,
            RetrofitTutorApiFactory(OkHttpClient(), Json { ignoreUnknownKeys = true }, FixedRequestInfo),
            FixedRequestInfo,
        )
    }

    private fun reply(code: Int) =
        MockResponse()
            .setResponseCode(code)
            .setHeader("Content-Type", "application/json")
            .setBody("{}")

    @Test
    fun `sends a rated session's feedback to the session path with the phone's facts`() =
        runTest {
            val repository = repository(backgroundScope)
            server.enqueue(reply(200))

            val result = repository.submit("s1", 4, " Too slow ", FeedbackKind.Tutor)

            assertEquals(FeedbackResult.Sent, result)
            val request = server.takeRequest()
            assertEquals("/api/sessions/s1/feedback", request.path)
            val body = request.body.readUtf8()
            assertEquals(
                """{"rating":4,"text":"Too slow","kind":"tutor","app_version":"1.2.3",""" +
                    """"device_model":"Test Phone","network":"wifi"}""",
                body,
            )
            assertEquals(0, repository.pending.first())
        }

    @Test
    fun `sends words without a rating to the general path`() =
        runTest {
            val repository = repository(backgroundScope)
            server.enqueue(reply(200))

            repository.submit(null, null, "please add dark mode", FeedbackKind.Idea)

            assertEquals("/api/feedback", server.takeRequest().path)
        }

    @Test
    fun `keeps feedback on the phone when the server is down and sends it later`() =
        runTest {
            val repository = repository(backgroundScope)
            server.enqueue(reply(503))

            val first = repository.submit("s1", 3, "", FeedbackKind.Other)

            assertEquals(FeedbackResult.Saved, first)
            assertEquals(1, repository.pending.first())

            server.enqueue(reply(200))
            repository.flush()

            assertEquals(0, repository.pending.first())
            assertEquals(2, server.requestCount)
        }

    @Test
    fun `a newer rating for the same session replaces the one that is waiting`() =
        runTest {
            val repository = repository(backgroundScope)
            server.enqueue(reply(503))
            server.enqueue(reply(503))

            repository.submit("s1", 2, "", FeedbackKind.Other)
            repository.submit("s1", 5, "", FeedbackKind.Other)

            assertEquals(1, repository.pending.first())
        }

    @Test
    fun `without a server set up the feedback waits on the phone`() =
        runTest {
            val repository = repository(backgroundScope, configured = false)

            val result = repository.submit("s1", 4, "", FeedbackKind.Other)

            assertEquals(FeedbackResult.Saved, result)
            assertEquals(0, server.requestCount)
        }

    @Test
    fun `a session the server no longer knows keeps the words as general feedback`() =
        runTest {
            val repository = repository(backgroundScope)
            server.enqueue(reply(404))
            server.enqueue(reply(200))

            val result = repository.submit("gone", 2, "Slow replies", FeedbackKind.Bug)

            assertEquals(FeedbackResult.Sent, result)
            server.takeRequest()
            assertEquals("/api/feedback", server.takeRequest().path)
        }

    @Test
    fun `a refusal that can never work is dropped instead of kept forever`() =
        runTest {
            val repository = repository(backgroundScope)
            server.enqueue(reply(422))

            val result = repository.submit("s1", 4, "", FeedbackKind.Other)

            assertEquals(FeedbackResult.Sent, result)
            assertEquals(0, repository.pending.first())
        }

    @Test
    fun `a wrong token keeps the feedback for later`() =
        runTest {
            val repository = repository(backgroundScope)
            server.enqueue(reply(401))

            assertEquals(FeedbackResult.Saved, repository.submit("s1", 4, "", FeedbackKind.Other))
        }
}
