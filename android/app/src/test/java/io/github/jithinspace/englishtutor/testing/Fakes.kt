package io.github.jithinspace.englishtutor.testing

import io.github.jithinspace.englishtutor.audio.Player
import io.github.jithinspace.englishtutor.audio.Recorder
import io.github.jithinspace.englishtutor.audio.Recording
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.TurnResult
import io.github.jithinspace.englishtutor.data.TutorRepository
import io.github.jithinspace.englishtutor.data.settings.ServerSettings
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import io.github.jithinspace.englishtutor.data.settings.TokenCipher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import java.io.File

class FakeTutorRepository : TutorRepository {
    val startResults = ArrayDeque<Outcome<SessionStart>>()
    val turnResults = ArrayDeque<Outcome<TurnResult>>()
    val endResults = ArrayDeque<Outcome<SessionSummary>>()
    val sentFiles = mutableListOf<File>()

    override suspend fun startSession(): Outcome<SessionStart> = startResults.removeFirst()

    override suspend fun sendTurn(
        sessionId: String,
        recording: File,
    ): Outcome<TurnResult> {
        sentFiles += recording
        return turnResults.removeFirst()
    }

    override suspend fun endSession(sessionId: String): Outcome<SessionSummary> = endResults.removeFirst()
}

class FakeRecorder(
    private val directory: File,
) : Recorder {
    var available = true
    var nextDurationMillis = 2_000L
    var isRecording = false
        private set
    private var count = 0

    override fun start(): Boolean {
        if (!available) return false
        isRecording = true
        return true
    }

    override suspend fun stop(): Recording? {
        if (!isRecording) return null
        isRecording = false
        val file = File(directory, "turn-${count++}.wav").apply { writeBytes(ByteArray(64)) }
        return Recording(file, nextDurationMillis)
    }

    override fun cancel() {
        isRecording = false
    }
}

class FakePlayer : Player {
    val played = mutableListOf<ReplyAudio>()

    override suspend fun play(audio: ReplyAudio) {
        played += audio
    }
}

class FakeSettingsRepository(
    url: String? = null,
    token: String? = null,
) : SettingsRepository {
    private val url = MutableStateFlow(url)
    private val token = MutableStateFlow(token)
    var saveCount = 0
        private set

    override val isConfigured =
        combine(this.url, this.token) { savedUrl, savedToken ->
            savedUrl != null &&
                savedToken != null
        }

    override suspend fun serverSettings(): ServerSettings? {
        val savedUrl = url.value ?: return null
        val savedToken = token.value ?: return null
        return ServerSettings(savedUrl, savedToken)
    }

    override suspend fun serverUrl(): String? = url.value

    override suspend fun hasToken(): Boolean = token.value != null

    override suspend fun save(
        serverUrl: String,
        token: String?,
    ) {
        saveCount++
        url.value = serverUrl
        if (token != null) this.token.value = token
    }

    fun savedToken(): String? = token.value
}

/** Reversible stand-in for the Android Keystore cipher. */
class FakeTokenCipher : TokenCipher {
    override fun encrypt(plaintext: String): String = "enc:" + plaintext.reversed()

    override fun decrypt(ciphertext: String): String? = ciphertext.removePrefix("enc:").reversed()
}
