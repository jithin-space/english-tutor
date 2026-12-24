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
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Base64
import java.util.concurrent.TimeUnit

/** The `heard` line of an early stream (#298): the learner's words come before any sound. */
class HeardLineTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val early = FakeEarlyReplies()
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
                early,
            )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private val heardLine = """{"type":"heard","transcript":"I goed home"}"""
    private val audio = """{"type":"audio","index":0,"format":"mp3","audio_base64":"${Base64.getEncoder().encodeToString(
        byteArrayOf(1),
    )}"}"""
    private val turn = """{"type":"turn","turn_id":7,"transcript":"I goed home","reply":"Nice!","corrections":[]}"""

    private fun send(vararg lines: String): TurnResult {
        server.enqueue(
            MockResponse()
                .setHeader(
                    "Content-Type",
                    "application/x-ndjson",
                ).setBody(lines.joinToString("\n", postfix = "\n")),
        )
        val wav = folder.newFile().apply { writeBytes("RIFF-test".toByteArray()) }
        return (runBlocking { repository.sendTurn("abc", wav, "key") } as Outcome.Success).value
    }

    @Test
    fun `an early request asks for the heard line`() {
        runBlocking { early.setEnabled(true) }

        send(heardLine, audio, turn, """{"type":"done"}""")

        assertEquals("1", server.takeRequest().getHeader("X-Stream-Heard"))
    }

    @Test
    fun `without early replies the header is not sent`() {
        send(turn, audio, """{"type":"done"}""")

        assertNull(server.takeRequest().getHeader("X-Stream-Heard"))
    }

    @Test
    fun `the learner's words are known at once, before the sound and the turn`() {
        runBlocking { early.setEnabled(true) }

        val result = send(heardLine, audio, turn, """{"type":"done"}""")

        assertEquals("I goed home", result.heard)
        assertEquals(1, runBlocking { result.chunks!!.toList() }.size)
        assertEquals("Nice!", (runBlocking { result.textLater!!.await() } as Outcome.Success).value.reply)
    }

    @Test
    fun `a tutor failure after heard arrives as a failure of the text, nothing is saved`() {
        runBlocking { early.setEnabled(true) }

        val result = send(heardLine, """{"type":"error","code":"tutor_timeout"}""")

        assertEquals("I goed home", result.heard)
        runBlocking { result.chunks!!.toList() }
        assertEquals(TutorError.TutorTimeout, (runBlocking { result.textLater!!.await() } as Outcome.Failure).error)
    }

    @Test
    fun `a stream without heard keeps working as before`() {
        runBlocking { early.setEnabled(true) }

        val result = send(audio, turn, """{"type":"done"}""")

        assertNull(result.heard)
        assertEquals("Nice!", (runBlocking { result.textLater!!.await() } as Outcome.Success).value.reply)
    }
}
