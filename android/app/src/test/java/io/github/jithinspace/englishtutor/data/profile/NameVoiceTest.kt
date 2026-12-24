package io.github.jithinspace.englishtutor.data.profile

import io.github.jithinspace.englishtutor.data.api.RetrofitTutorApiFactory
import io.github.jithinspace.englishtutor.testing.FakePlayer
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
import java.util.Base64

/** "Hear it" (#278): the call to `POST /me/name/speak` and what the learner is told for each answer. */
class NameVoiceTest {
    private val server = MockWebServer()
    private val player = FakePlayer()
    private lateinit var voice: ServerNameVoice

    @Before
    fun setUp() {
        server.start()
        val settings = FakeSettingsRepository(url = server.url("/api/").toString(), token = "test-token")
        val factory = RetrofitTutorApiFactory(OkHttpClient(), Json { ignoreUnknownKeys = true }, FixedRequestInfo)
        voice = ServerNameVoice(settings, factory, player)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `the spelling goes to the server and its audio is played`() =
        runTest {
            val audio = Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3))
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "application/json")
                    .setBody("""{"spoken":"Ji-thin","audio_format":"mp3","audio_base64":"$audio"}"""),
            )

            val heard = voice.hear("Ji-thin")

            assertEquals(NameHeard.Played, heard)
            assertEquals(
                listOf(1, 2, 3),
                player.played
                    .single()
                    .bytes
                    .map { it.toInt() },
            )
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/api/me/name/speak", request.path)
            assertEquals("""{"name_sound":"Ji-thin"}""", request.body.readUtf8())
        }

    @Test
    fun `each problem the server can answer has its own result and plays nothing`() =
        runTest {
            val answers = listOf(422 to NameHeard.NotSpeakable, 429 to NameHeard.LimitReached, 500 to NameHeard.Failed)
            answers.forEach { (status, _) -> server.enqueue(MockResponse().setResponseCode(status)) }

            val results = answers.map { voice.hear("Jithin") }

            assertEquals(answers.map { it.second }, results)
            assertEquals(0, player.played.size)
        }

    @Test
    fun `an answer without audio is not speakable`() =
        runTest {
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "application/json")
                    .setBody("""{"spoken":"Jithin","audio_format":null,"audio_base64":null}"""),
            )

            assertEquals(NameHeard.NotSpeakable, voice.hear("Jithin"))
        }
}
