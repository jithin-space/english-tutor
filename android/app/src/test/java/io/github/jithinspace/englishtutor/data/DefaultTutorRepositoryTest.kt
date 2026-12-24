package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.audio.CompressedAudio
import io.github.jithinspace.englishtutor.data.api.RetrofitTutorApiFactory
import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.testing.FakeAudioCompressor
import io.github.jithinspace.englishtutor.testing.FakeEarlyReplies
import io.github.jithinspace.englishtutor.testing.FakeFocusRepository
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FixedRequestInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.util.Base64
import java.util.concurrent.TimeUnit

class DefaultTutorRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val focus = FakeFocusRepository()
    private val compressor = FakeAudioCompressor()
    private val authState = AuthState()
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
                focus,
                compressor,
                authState,
                early,
            )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `starts a session with the bearer token and decodes the greeting audio`() =
        runTest {
            val audio = byteArrayOf(1, 2, 3)
            server.enqueue(
                json(
                    """{"session_id":"abc","greeting":"Hi!","audio_format":"mp3",
                    |"audio_base64":"${Base64.getEncoder().encodeToString(audio)}"}
                    """.trimMargin(),
                ),
            )

            val result = repository.startSession() as Outcome.Success

            assertEquals("abc", result.value.sessionId)
            assertEquals("Hi!", result.value.greeting)
            assertArrayEquals(audio, result.value.audio?.bytes)
            assertEquals("mp3", result.value.audio?.format)
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/api/sessions", request.path)
            assertEquals("Bearer test-token", request.getHeader("Authorization"))
        }

    @Test
    fun `asks for the learner's own topic or for the tutor's pick`() =
        runTest {
            val body = """{"session_id":"abc","greeting":"Hi!","topic":"my trip to Kochi"}"""
            server.enqueue(json(body))
            server.enqueue(json("""{"session_id":"def","greeting":"Hi!"}"""))

            val own = repository.startSession("my trip to Kochi") as Outcome.Success
            val ownBody = server.takeRequest().body.readUtf8()
            val picked = repository.startSession(null) as Outcome.Success
            val pickBody = server.takeRequest().body.readUtf8()

            assertEquals("my trip to Kochi", own.value.topic)
            assertTrue(ownBody.contains(""""topic_mode":"free""""))
            assertTrue(ownBody.contains(""""topic":"my trip to Kochi""""))
            assertNull(picked.value.topic)
            assertTrue(pickBody.contains(""""topic_mode":"tutor_pick""""))
        }

    @Test
    fun `a session with a length sends it and keeps the length the server echoes`() =
        runTest {
            server.enqueue(json("""{"session_id":"abc","greeting":"Hi!","minutes":10}"""))
            server.enqueue(json("""{"session_id":"def","greeting":"Hi!"}"""))

            val timed = repository.startSession(null, 10) as Outcome.Success
            val timedBody = server.takeRequest().body.readUtf8()
            val open = repository.startSession() as Outcome.Success
            val openBody = server.takeRequest().body.readUtf8()

            assertEquals(10, timed.value.minutes)
            assertTrue(timedBody.contains(""""minutes":10"""))
            assertNull(open.value.minutes)
            assertFalse(openBody.contains("minutes"))
        }

    @Test
    fun `a goodbye reply, plain or streamed, carries the end_session flag`() {
        server.enqueue(
            json("""{"turn_id":1,"transcript":"Bye","reply":"Goodbye!","corrections":[],"end_session":true}"""),
        )
        val wav = folder.newFile().apply { writeBytes("RIFF-test".toByteArray()) }

        val plain = runBlocking { repository.sendTurn("abc", wav, "key") } as Outcome.Success
        val streamed =
            streamed(
                """{"type":"turn","turn_id":2,"transcript":"Bye","reply":"Goodbye!",""" +
                    """"corrections":[],"end_session":true}""",
                """{"type":"done"}""",
            )

        assertTrue(plain.value.endSession)
        assertTrue(streamed.endSession)
    }

    @Test
    fun `a session carries the tutor name the server used`() =
        runTest {
            server.enqueue(json("""{"session_id":"abc","greeting":"Hi!","tutor_name":"Asha"}"""))
            server.enqueue(json("""{"session_id":"def","greeting":"Hi!"}"""))

            val named = repository.startSession() as Outcome.Success
            val unnamed = repository.startSession() as Outcome.Success

            assertEquals("Asha", named.value.tutorName)
            assertNull(unnamed.value.tutorName)
        }

    @Test
    fun `changing the topic posts it and returns the tutor's line`() =
        runTest {
            server.enqueue(json("""{"topic":"my holiday","reply":"Where did you go?"}"""))

            val result = repository.changeTopic("abc", "my holiday") as Outcome.Success
            val request = server.takeRequest()

            assertEquals("my holiday", result.value.topic)
            assertEquals("Where did you go?", result.value.reply)
            assertNull(result.value.audio)
            assertEquals("/api/sessions/abc/topic", request.path)
            assertTrue(request.body.readUtf8().contains(""""topic":"my holiday""""))
        }

    @Test
    fun `sends the recording as a multipart audio field and maps corrections`() =
        runTest {
            server.enqueue(
                json(
                    """{"turn_id":1,"transcript":"I goed home","reply":"Nice!","audio_format":null,
                    |"audio_base64":null,"corrections":[{"original":"goed","corrected":"went",
                    |"explanation":"Irregular past tense.","pattern":"past_tense"}]}
                    """.trimMargin(),
                ),
            )
            val wav = folder.newFile("turn.wav").apply { writeBytes("RIFF-test".toByteArray()) }

            val result = repository.sendTurn("abc", wav, "key-1") as Outcome.Success

            assertEquals("I goed home", result.value.transcript)
            assertEquals(listOf(Correction("goed", "went", "Irregular past tense.")), result.value.corrections)
            assertNull(result.value.audio)
            val request = server.takeRequest()
            assertEquals("/api/sessions/abc/turns/stream", request.path)
            assertEquals("key-1", request.getHeader("Idempotency-Key"))
            assertEquals("1.2.3", request.getHeader("X-App-Version"))
            assertEquals("wifi", request.getHeader("X-Network-Type"))
            val body = request.body.readUtf8()
            assertTrue(body.contains("name=\"audio\"; filename=\"turn.wav\""))
            assertTrue(body.contains("Content-Type: audio/wav"))
            assertTrue(body.contains("RIFF-test"))
        }

    private fun ndjson(vararg lines: String) =
        MockResponse()
            .setHeader("Content-Type", "application/x-ndjson")
            .setBody(lines.joinToString("\n", postfix = "\n"))

    private fun audioLine(
        index: Int,
        bytes: ByteArray,
    ) = """{"type":"audio","index":$index,"format":"mp3","audio_base64":"${Base64.getEncoder().encodeToString(
        bytes,
    )}"}"""

    private val turnLine =
        """{"type":"turn","turn_id":7,"transcript":"I goed home","reply":"Nice! Tell me more.",""" +
            """"corrections":[{"original":"goed","corrected":"went","explanation":"Irregular.",""" +
            """"pattern":"past_tense"}]}"""

    private fun streamed(vararg lines: String): TurnResult {
        server.enqueue(ndjson(*lines))
        val wav = folder.newFile().apply { writeBytes("RIFF-test".toByteArray()) }
        return (runBlocking { repository.sendTurn("abc", wav, "key") } as Outcome.Success).value
    }

    @Test
    fun `a streamed turn gives the text first and the sentences in order`() {
        val turn =
            streamed(
                turnLine,
                audioLine(0, byteArrayOf(1)),
                audioLine(1, byteArrayOf(2, 3)),
                """{"type":"done"}""",
            )

        assertEquals("Nice! Tell me more.", turn.reply)
        assertEquals(7, turn.turnId)
        assertEquals(listOf(Correction("goed", "went", "Irregular.")), turn.corrections)
        val sentences = runBlocking { turn.chunks!!.toList() }
        assertEquals(listOf(listOf<Byte>(1), listOf<Byte>(2, 3)), sentences.map { it.bytes.toList() })
        assertEquals("/api/sessions/abc/turns/stream", server.takeRequest().path)
    }

    private fun earlyTurn(vararg lines: String): TurnResult {
        runBlocking { early.setEnabled(true) }
        return streamed(*lines)
    }

    @Test
    fun `an early stream plays first and the turn line follows`() {
        val turn =
            earlyTurn(audioLine(0, byteArrayOf(1)), audioLine(1, byteArrayOf(2)), turnLine, """{"type":"done"}""")

        assertEquals("", turn.reply)
        val sentences = runBlocking { turn.chunks!!.toList() }
        val text = (runBlocking { turn.textLater!!.await() } as Outcome.Success).value
        assertEquals(2, sentences.size)
        assertEquals("Nice! Tell me more.", text.reply)
        assertEquals(7, text.turnId)
        assertEquals("/api/sessions/abc/turns/stream?early=true", server.takeRequest().path)
    }

    @Test
    fun `an early stream that fails after the first sentence gives a failure, not a turn`() {
        val turn = earlyTurn(audioLine(0, byteArrayOf(1)), """{"type":"error","code":"internal_error"}""")

        runBlocking { turn.chunks!!.toList() }

        val failure = runBlocking { turn.textLater!!.await() } as Outcome.Failure
        assertEquals(TutorError.Server(0, null), failure.error)
    }

    @Test
    fun `an early stream keeps the tutor's own error codes`() {
        val turn = earlyTurn(audioLine(0, byteArrayOf(1)), """{"type":"error","code":"tutor_timeout"}""")

        runBlocking { turn.chunks!!.toList() }

        assertEquals(TutorError.TutorTimeout, (runBlocking { turn.textLater!!.await() } as Outcome.Failure).error)
    }

    @Test
    fun `an early stream cut before the turn line is a network failure`() {
        val turn = earlyTurn(audioLine(0, byteArrayOf(1)))

        runBlocking { turn.chunks!!.toList() }

        assertEquals(TutorError.Network, (runBlocking { turn.textLater!!.await() } as Outcome.Failure).error)
    }

    @Test
    fun `an early stream is read to its turn line even when nobody plays the sound`() {
        val turn =
            earlyTurn(audioLine(0, byteArrayOf(1)), audioLine(1, byteArrayOf(2)), turnLine, """{"type":"done"}""")

        // The sound is never collected, as when the learner starts a replay: the turn must still arrive.
        turn.release()

        val text = (runBlocking { turn.textLater!!.await() } as Outcome.Success).value
        assertEquals("Nice! Tell me more.", text.reply)
    }

    @Test
    fun `a repeated or lower index is skipped`() {
        val turn =
            streamed(turnLine, audioLine(0, byteArrayOf(1)), audioLine(0, byteArrayOf(9)), audioLine(1, byteArrayOf(2)))

        val sentences = runBlocking { turn.chunks!!.toList() }

        assertEquals(listOf(1.toByte(), 2.toByte()), sentences.map { it.bytes.single() })
    }

    @Test
    fun `audio_error ends the audio and keeps the text`() {
        val turn =
            streamed(turnLine, audioLine(0, byteArrayOf(1)), """{"type":"audio_error"}""", audioLine(1, byteArrayOf(2)))

        assertEquals("Nice! Tell me more.", turn.reply)
        assertEquals(1, runBlocking { turn.chunks!!.toList() }.size)
    }

    @Test
    fun `a stream cut short or with a broken line still ends quietly`() {
        val turn = streamed(turnLine, audioLine(0, byteArrayOf(1)), "{not json")

        assertEquals(1, runBlocking { turn.chunks!!.toList() }.size)
    }

    @Test
    fun `a stream that starts with neither a turn nor an audio line is a network failure`() {
        server.enqueue(ndjson("""{"type":"done"}"""))
        val wav = folder.newFile().apply { writeBytes("RIFF-test".toByteArray()) }

        val result = runBlocking { repository.sendTurn("abc", wav, "key") }

        assertEquals(TutorError.Network, (result as Outcome.Failure).error)
    }

    @Test
    fun `a server error before the stream keeps its normal error`() {
        server.enqueue(json("""{"detail":"Down","code":"tutor_unreachable"}""", 503))
        val wav = folder.newFile().apply { writeBytes("RIFF-test".toByteArray()) }

        val result = runBlocking { repository.sendTurn("abc", wav, "key") }

        assertEquals(TutorError.TutorUnreachable, (result as Outcome.Failure).error)
    }

    @Test
    fun `a plain JSON answer from a proxy still works, with the audio as one sentence`() =
        runTest {
            val audio = Base64.getEncoder().encodeToString(byteArrayOf(5))
            server.enqueue(
                json(
                    """{"turn_id":2,"transcript":"Hi","reply":"Hello!","audio_format":"mp3",
                    |"audio_base64":"$audio","corrections":[]}
                    """.trimMargin(),
                ),
            )
            val wav = folder.newFile("turn.wav").apply { writeBytes("RIFF-test".toByteArray()) }

            val turn = (repository.sendTurn("abc", wav, "key") as Outcome.Success).value

            assertEquals(1, turn.chunks!!.toList().size)
            assertArrayEquals(byteArrayOf(5), turn.audio?.bytes)
        }

    @Test
    fun `uploads the compressed copy when there is one, then deletes it`() =
        runTest {
            server.enqueue(
                json(
                    """{"turn_id":1,"transcript":"Hi","reply":"Hello!","audio_format":null,
                    |"audio_base64":null,"corrections":[]}
                    """.trimMargin(),
                ),
            )
            val wav = folder.newFile("turn.wav").apply { writeBytes("RIFF-test".toByteArray()) }
            val m4a = folder.newFile("turn.m4a").apply { writeBytes("m4a-bytes".toByteArray()) }
            compressor.result = CompressedAudio(m4a, "audio/mp4")

            repository.sendTurn("abc", wav, "key-2") as Outcome.Success

            val body = server.takeRequest().body.readUtf8()
            assertTrue(body.contains("filename=\"turn.m4a\""))
            assertTrue(body.contains("Content-Type: audio/mp4"))
            assertTrue(body.contains("m4a-bytes"))
            assertFalse(m4a.exists())
            assertTrue("the original WAV stays for retries", wav.exists())
        }

    @Test
    fun `retries once with the WAV when the server cannot read the compressed file`() =
        runTest {
            server.enqueue(json("""{"detail":"Damaged","code":"audio_unreadable"}""", 422))
            server.enqueue(
                json(
                    """{"turn_id":1,"transcript":"Hi","reply":"Hello!","audio_format":null,
                    |"audio_base64":null,"corrections":[]}
                    """.trimMargin(),
                ),
            )
            val wav = folder.newFile("turn.wav").apply { writeBytes("RIFF-test".toByteArray()) }
            val m4a = folder.newFile("turn.m4a").apply { writeBytes("m4a-bytes".toByteArray()) }
            compressor.result = CompressedAudio(m4a, "audio/mp4")

            repository.sendTurn("abc", wav, "key-3") as Outcome.Success

            val first = server.takeRequest()
            val second = server.takeRequest()
            assertTrue(first.body.readUtf8().contains("filename=\"turn.m4a\""))
            assertTrue(second.body.readUtf8().contains("filename=\"turn.wav\""))
            assertEquals("key-3", second.getHeader("Idempotency-Key"))
        }

    @Test
    fun `ends a session and maps the summary`() =
        runTest {
            server.enqueue(
                json(
                    """{"session_id":"abc","summary":"Good work.","strengths":["Fluent"],
                    |"errors":[{"pattern":"articles","example":"I went to office","fix":"to the office"}],
                    |"focus_next":["Articles"]}
                    """.trimMargin(),
                ),
            )

            val result = repository.endSession("abc") as Outcome.Success

            assertEquals(
                SessionSummary(
                    summary = "Good work.",
                    strengths = listOf("Fluent"),
                    errors = listOf(ErrorNote("Articles", "I went to office", "to the office")),
                    focusNext = listOf("Articles"),
                ),
                result.value,
            )
            assertEquals("/api/sessions/abc/end", server.takeRequest().path)
        }

    @Test
    fun `reads who spoke and the streak from a finished session`() =
        runTest {
            server.enqueue(
                json(
                    """{"session_id":"abc","summary":"Good.","learner_words":412,"tutor_words":253,
                    |"learner_word_share":0.62,"current_streak_days":5,"practised_today":true}
                    """.trimMargin(),
                ),
            )

            val result = (repository.endSession("abc") as Outcome.Success).value

            assertEquals(412, result.learnerWords)
            assertEquals(253, result.tutorWords)
            assertEquals(0.62f, result.learnerWordShare, 0.001f)
            assertEquals(5, result.currentStreakDays)
            assertTrue(result.practisedToday)
        }

    @Test
    fun `keeps the focus areas of a finished session for the home screen`() =
        runTest {
            server.enqueue(
                json(
                    """{"session_id":"abc","summary":"Good.",
                    |"errors":[{"pattern":"articles","example":"I went to office","fix":"to the office"}]}
                    """.trimMargin(),
                ),
            )

            repository.endSession("abc")

            assertEquals(
                listOf(FocusArea("Articles", "I went to office", "to the office")),
                focus.areas.first(),
            )
        }

    @Test
    fun `reads the streak and the last seven days from stats`() =
        runTest {
            server.enqueue(
                json(
                    """{"current_streak_days":3,"longest_streak_days":5,"practised_today":true,
                    |"practice_days_last_7":4,"minutes_last_7":37.6,"practice_days_last_30":9,"total_sessions":12,
                    |"last_7_days":[{"date":"2026-12-11","sessions":0,"learner_words":0},
                    |{"date":"2026-12-12","sessions":2,"learner_words":80,"minutes":12.5}]}
                    """.trimMargin(),
                ),
            )

            val result = repository.stats() as Outcome.Success

            assertEquals(5, result.value.longestStreakDays)
            assertEquals(12, result.value.totalSessions)
            assertEquals(3, result.value.currentStreakDays)
            assertTrue(result.value.practisedToday)
            assertEquals(listOf(0, 2), result.value.last7Days.map { it.sessions })
            assertEquals(37.6, result.value.minutesLast7, 0.001)
            assertEquals(listOf(0.0, 12.5), result.value.last7Days.map { it.minutes })
            val today = result.value.last7Days.last()
            assertEquals(LocalDate.of(2026, 12, 12), today.date)
            assertEquals("/api/stats", server.takeRequest().path)
        }

    @Test
    fun `reports the first sound as a small JSON body to the turn's own path`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(204))

            repository.reportFirstSound("abc", 4, 2400)

            val request = server.takeRequest()
            assertEquals("/api/sessions/abc/turns/4/first-sound", request.path)
            assertEquals("""{"first_sound_ms":2400}""", request.body.readUtf8())
        }

    @Test
    fun `retries the first sound once when the turn is not saved yet`() =
        runTest {
            server.enqueue(json("""{"detail":"no turn","code":"turn_not_found"}""", 404))
            server.enqueue(MockResponse().setResponseCode(204))

            repository.reportFirstSound("abc", 4, 2400)

            assertEquals(2, server.requestCount)
        }

    @Test
    fun `keeps trying the first sound while the turn is not saved, then drops it without throwing`() =
        runTest {
            repeat(5) { server.enqueue(json("""{"detail":"no turn","code":"turn_not_found"}""", 404)) }

            repository.reportFirstSound("abc", 4, 2400)

            assertEquals(5, server.requestCount)
        }

    @Test
    fun `the first sound is saved on a late retry`() =
        runTest {
            repeat(3) { server.enqueue(json("""{"detail":"no turn","code":"turn_not_found"}""", 404)) }
            server.enqueue(MockResponse().setResponseCode(204))

            repository.reportFirstSound("abc", 4, 2400)

            assertEquals(4, server.requestCount)
        }

    @Test
    fun `maps HTTP errors to tutor errors`() =
        runTest {
            val cases =
                listOf(
                    401 to TutorError.Unauthorized,
                    404 to TutorError.SessionGone,
                    409 to TutorError.SessionGone,
                    413 to TutorError.RecordingTooLong,
                    415 to TutorError.InvalidAudio,
                    422 to TutorError.NoSpeech("No speech heard"),
                    503 to TutorError.Unavailable("No speech heard"),
                    500 to TutorError.Server(500, "No speech heard"),
                )
            for ((code, expected) in cases) {
                server.enqueue(json("""{"detail":"No speech heard"}""", code))
                assertEquals("HTTP $code", Outcome.Failure(expected), repository.startSession())
            }
        }

    @Test
    fun `a consent_required answer tells the app to show the consent page`() =
        runTest {
            var events = 0
            val job =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    authState.consentRequired.collect { events++ }
                }
            server.enqueue(json("""{"detail":"Agree first","code":"consent_required"}""", 403))

            val result = repository.startSession()

            assertEquals(Outcome.Failure(TutorError.ConsentRequired), result)
            assertEquals(1, events)
            job.cancel()
        }

    @Test
    fun `maps the server's error codes to specific errors`() =
        runTest {
            val cases =
                listOf(
                    Triple(422, "audio_unreadable", TutorError.AudioUnreadable),
                    Triple(503, "stt_failed", TutorError.SpeechRecognitionFailed),
                    Triple(503, "tutor_timeout", TutorError.TutorTimeout),
                    Triple(503, "tutor_unreachable", TutorError.TutorUnreachable),
                    Triple(502, "tutor_refused", TutorError.TutorDeclined),
                    Triple(503, "tutor_busy", TutorError.TutorBusy),
                    Triple(503, "server_misconfigured", TutorError.ServerMisconfigured),
                    Triple(503, "tutor_unavailable", TutorError.Unavailable("Oops")),
                    Triple(422, "no_speech", TutorError.NoSpeech("Oops")),
                )
            for ((status, code, expected) in cases) {
                server.enqueue(json("""{"detail":"Oops","code":"$code"}""", status))
                assertEquals(code, Outcome.Failure(expected), repository.startSession())
            }
        }

    @Test
    fun `ignores FastAPI validation details that are not text`() =
        runTest {
            server.enqueue(json("""{"detail":[{"loc":["body"],"msg":"field required"}]}""", 422))

            assertEquals(Outcome.Failure(TutorError.NoSpeech(null)), repository.startSession())
        }

    @Test
    fun `reports a timeout when the server does not answer`() =
        runTest {
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

            assertEquals(Outcome.Failure(TutorError.Timeout), repository.startSession())
        }

    @Test
    fun `reports a network error when the connection drops`() =
        runTest {
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

            assertEquals(Outcome.Failure(TutorError.Network), repository.startSession())
        }

    @Test
    fun `reports an unreadable response as a server error`() =
        runTest {
            server.enqueue(json("""{"unexpected":true}"""))

            assertEquals(Outcome.Failure(TutorError.Server(0, null)), repository.startSession())
        }

    @Test
    fun `a refused token tells the app to go back to Connect`() =
        runTest {
            server.enqueue(json("""{"detail":"bad token"}""", code = 401))
            val refused = mutableListOf<Unit>()
            val job =
                launch(UnconfinedTestDispatcher(testScheduler)) { authState.tokenRefused.collect { refused += it } }

            val result = repository.startSession()

            assertEquals(Outcome.Failure(TutorError.Unauthorized), result)
            assertEquals(1, refused.size)
            assertTrue(authState.signedOutNotice.value)
            job.cancel()
        }

    @Test
    fun `asks for settings before calling the server`() =
        runTest {
            val unconfigured =
                DefaultTutorRepository(
                    FakeSettingsRepository(),
                    RetrofitTutorApiFactory(OkHttpClient(), Json, FixedRequestInfo),
                    FakeFocusRepository(),
                    FakeAudioCompressor(),
                    AuthState(),
                    FakeEarlyReplies(),
                )

            assertEquals(Outcome.Failure(TutorError.NotConfigured), unconfigured.startSession())
            assertEquals(0, server.requestCount)
        }

    private fun json(
        body: String,
        code: Int = 200,
    ) = MockResponse()
        .setResponseCode(code)
        .setHeader("Content-Type", "application/json")
        .setBody(body)
}
