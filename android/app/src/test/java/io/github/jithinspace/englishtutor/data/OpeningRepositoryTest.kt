package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.RetrofitTutorApiFactory
import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.testing.FakeAudioCompressor
import io.github.jithinspace.englishtutor.testing.FakeEarlyReplies
import io.github.jithinspace.englishtutor.testing.FakeFocusRepository
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FixedRequestInfo
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Lily's guided opening on the wire: GET /opening, GET /plan, the suggestion id and the action on a turn. */
class OpeningRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private lateinit var repository: DefaultTutorRepository

    @Before
    fun setUp() {
        server.start()
        val client = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
        val settings = FakeSettingsRepository(url = server.url("/api/").toString(), token = "test-token")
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

    private fun json(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)

    @Test
    fun `an unfinished activity comes as a resume offer with Lily's last line`() =
        runTest {
            server.enqueue(
                json(
                    """{"kind":"resume","suggestion":{"id":"a12","type":"roleplay","title":"Client call",
                    |"why":"You stopped halfway","recap":"And what is your price?"},"note":null,
                    |"actions":["start_activity","resume_activity","none"]}
                    """.trimMargin(),
                ),
            )

            val opening = (repository.opening() as Outcome.Success).value

            val suggestion = opening.suggestion!!
            assertEquals("a12", suggestion.id)
            assertEquals("Client call", suggestion.title)
            assertEquals("And what is your price?", suggestion.recap)
            assertTrue(suggestion.isResume)
            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/api/opening", request.path)
            assertEquals(ZoneId.systemDefault().id, request.getHeader("X-Timezone"))
        }

    @Test
    fun `a normal step has no recap and carries the plan note`() =
        runTest {
            server.enqueue(
                json(
                    """{"kind":"step","suggestion":{"id":"s3f9c1d2","type":"topic","title":"Articles",
                    |"why":"A mistake that keeps coming back","recap":null},
                    |"note":"I moved Articles to this week's focus.","actions":[]}
                    """.trimMargin(),
                ),
            )

            val opening = (repository.opening() as Outcome.Success).value

            assertFalse(opening.suggestion!!.isResume)
            assertEquals("I moved Articles to this week's focus.", opening.note)
        }

    @Test
    fun `a new learner has no suggestion, and an unknown type is still shown by its title`() =
        runTest {
            server.enqueue(json("""{"kind":"free","suggestion":null,"note":null,"actions":["none"]}"""))
            server.enqueue(
                json(
                    """{"kind":"step","suggestion":{"id":"x1","type":"hologram","title":"Try this","why":"New"},
                    |"future_field":1}
                    """.trimMargin(),
                ),
            )
            server.enqueue(json("""{"kind":"step","suggestion":{"id":"x2","type":"topic","title":"","why":""}}"""))

            val free = (repository.opening() as Outcome.Success).value
            val unknown = (repository.opening() as Outcome.Success).value
            val untitled = (repository.opening() as Outcome.Success).value

            assertNull(free.suggestion)
            assertEquals("hologram", unknown.suggestion!!.type)
            assertEquals("Try this", unknown.suggestion!!.title)
            assertNull("a suggestion with no title says nothing, so Home keeps Start", untitled.suggestion)
        }

    @Test
    fun `an opening that fails is a failure the caller can ignore`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(403).setBody("""{"code":"consent_required"}"""))

            assertEquals(Outcome.Failure(TutorError.ConsentRequired), repository.opening())
        }

    @Test
    fun `the plan is read as text`() =
        runTest {
            server.enqueue(
                json(
                    """{"focus_skill":"Articles","steps":[{"id":"s1","kind":"topic","title":"Articles","why":"Often"},
                    |{"id":"s2","kind":"words","title":"Three words","why":"Fresh"}],
                    |"change_note":"","updated_at":"2026-12-23T01:00:00Z"}
                    """.trimMargin(),
                ),
            )

            val plan = (repository.plan() as Outcome.Success).value

            assertEquals("Articles", plan.focusSkill)
            assertEquals(listOf("Articles", "Three words"), plan.steps.map { it.title })
            assertNull("an empty note is no note", plan.changeNote)
            assertEquals("/api/plan", server.takeRequest().path)
        }

    @Test
    fun `a tapped suggestion sends its id and learns whether the server took it`() =
        runTest {
            server.enqueue(
                json("""{"session_id":"a","greeting":"Hi","topic":"Client call","suggestion_accepted":true}"""),
            )
            server.enqueue(json("""{"session_id":"b","greeting":"Hi","suggestion_accepted":false}"""))
            server.enqueue(json("""{"session_id":"c","greeting":"Hi"}"""))

            val taken = (repository.startSession(suggestionId = "a12") as Outcome.Success).value
            val takenBody = server.takeRequest().body.readUtf8()
            val stale = (repository.startSession(suggestionId = "old") as Outcome.Success).value
            server.takeRequest()
            val plain = (repository.startSession() as Outcome.Success).value
            val plainBody = server.takeRequest().body.readUtf8()

            assertTrue(takenBody.contains(""""suggestion_id":"a12""""))
            assertEquals(true, taken.suggestionAccepted)
            assertEquals("Client call", taken.topic)
            assertEquals(false, stale.suggestionAccepted)
            assertNull(plain.suggestionAccepted)
            assertFalse(plainBody.contains("suggestion_id"))
        }

    @Test
    fun `a turn carries Lily's action and topic, and an unknown action is none`() {
        val wav = folder.newFile().apply { writeBytes("RIFF-test".toByteArray()) }
        server.enqueue(
            json(
                """{"turn_id":1,"transcript":"Yes","reply":"Great","action":"resume_activity","topic":"Client call"}""",
            ),
        )
        server.enqueue(json("""{"turn_id":2,"transcript":"Hm","reply":"Ok","action":"launch_rocket"}"""))
        server.enqueue(json("""{"turn_id":3,"transcript":"Hm","reply":"Ok"}"""))

        val accepted = runBlocking { repository.sendTurn("abc", wav, "k1") } as Outcome.Success
        val unknown = runBlocking { repository.sendTurn("abc", wav, "k2") } as Outcome.Success
        val old = runBlocking { repository.sendTurn("abc", wav, "k3") } as Outcome.Success

        assertEquals(LilyAction.ResumeActivity, accepted.value.action)
        assertEquals("Client call", accepted.value.topic)
        assertEquals(LilyAction.None, unknown.value.action)
        assertEquals(LilyAction.None, old.value.action)
        assertNull(old.value.topic)
    }

    @Test
    fun `a streamed turn line carries the action too`() {
        val wav = folder.newFile().apply { writeBytes("RIFF-test".toByteArray()) }
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/x-ndjson")
                .setBody(
                    """{"type":"turn","turn_id":1,"transcript":"Show me","reply":"Here","action":"show_progress"}""" +
                        "\n" + """{"type":"done"}""" + "\n",
                ),
        )

        val result = (runBlocking { repository.sendTurn("abc", wav, "k") } as Outcome.Success).value
        runBlocking { result.chunks?.toList() }

        assertEquals(LilyAction.ShowProgress, result.action)
    }
}
