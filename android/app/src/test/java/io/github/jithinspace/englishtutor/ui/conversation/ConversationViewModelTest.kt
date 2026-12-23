package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Correction
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.TopicChange
import io.github.jithinspace.englishtutor.data.TurnResult
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakePlayer
import io.github.jithinspace.englishtutor.testing.FakeRecorder
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeTapHint
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ConversationViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeTutorRepository()
    private val player = FakePlayer()
    private val sessionLength = FakeSessionLength()
    private val tapHint = FakeTapHint()
    private lateinit var recorder: FakeRecorder
    private lateinit var viewModel: ConversationViewModel

    private val greetingAudio = ReplyAudio(byteArrayOf(1), "mp3")
    private val replyAudio = ReplyAudio(byteArrayOf(2), "mp3")
    private val turn =
        TurnResult(
            transcript = "I goed to office",
            reply = "Which office?",
            corrections = listOf(Correction("goed", "went", "Irregular past tense.")),
            audio = replyAudio,
            turnId = 7,
        )
    private val summary = SessionSummary("Good session.", listOf("Fluent"), emptyList(), listOf("Articles"))

    @Before
    fun setUp() {
        recorder = FakeRecorder(folder.root)
        viewModel =
            ConversationViewModel(
                repository,
                recorder,
                player,
                FakeSettingsRepository("https://tutor.example.org/", "test-token"),
                sessionLength,
                tapHint,
            )
    }

    private fun startActiveSession() {
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi there!", greetingAudio))
        viewModel.startSession()
    }

    private fun speak() {
        viewModel.onTalkPressed()
        viewModel.onTalkReleased()
    }

    @Test
    fun `starting a session shows and plays the greeting`() {
        startActiveSession()

        val state = viewModel.state.value
        assertEquals(Phase.Active, state.phase)
        assertEquals(listOf("Hi there!"), state.messages.map { (it as ChatMessage.Tutor).text })
        assertEquals(listOf(greetingAudio), player.played)
        assertTrue(state.isConfigured)
    }

    @Test
    fun `a topic the learner chose is sent, shown and kept for a retry`() {
        repository.startResults += Outcome.Failure(TutorError.Network)
        viewModel.startSession("my trip to Kochi")

        repository.startResults += Outcome.Success(SessionStart("s1", "Tell me about Kochi.", null, "my trip to Kochi"))
        viewModel.retry()

        assertEquals(listOf<String?>("my trip to Kochi", "my trip to Kochi"), repository.startTopics)
        assertEquals("my trip to Kochi", viewModel.state.value.topic)
    }

    @Test
    fun `a session the tutor picks has no topic`() {
        startActiveSession()

        assertEquals(listOf<String?>(null), repository.startTopics)
        assertNull(viewModel.state.value.topic)
    }

    @Test
    fun `another topic adds a divider and the tutor's line, and keeps the transcript`() {
        startActiveSession()
        repository.topicResults += Outcome.Success(TopicChange("my holiday", "Where did you go?", greetingAudio))

        viewModel.changeTopic("my holiday")

        val state = viewModel.state.value
        assertEquals(listOf("my holiday"), repository.changedTopics)
        assertEquals("my holiday", state.topic)
        assertFalse(state.changingTopic)
        assertEquals(
            listOf("Hi there!", "my holiday", "Where did you go?"),
            state.messages.map {
                when (it) {
                    is ChatMessage.Tutor -> it.text
                    is ChatMessage.TopicChange -> it.topic
                    is ChatMessage.Learner -> it.transcript
                }
            },
        )
        assertEquals("Where did you go?", state.question?.text)
    }

    @Test
    fun `a topic the server refuses keeps the old one and can be tried again`() {
        startActiveSession()
        repository.topicResults += Outcome.Failure(TutorError.Network)
        viewModel.changeTopic("my holiday")

        assertEquals("my holiday", viewModel.state.value.topicFailed)
        assertNull(viewModel.state.value.topic)
        assertEquals(1, viewModel.state.value.messages.size)

        repository.topicResults += Outcome.Success(TopicChange("my holiday", "Where did you go?", null))
        viewModel.changeTopic("my holiday")

        assertNull(viewModel.state.value.topicFailed)
        assertEquals("my holiday", viewModel.state.value.topic)
    }

    @Test
    fun `the topic cannot change before a session or while a reply is pending`() {
        viewModel.changeTopic("my holiday")

        assertTrue(repository.changedTopics.isEmpty())
    }

    @Test
    fun `a failed start can be retried`() {
        repository.startResults += Outcome.Failure(TutorError.Network)
        viewModel.startSession()

        assertEquals(Phase.Idle, viewModel.state.value.phase)
        assertEquals(TutorError.Network, viewModel.state.value.error)
        assertEquals(RetryAction.StartSession, viewModel.state.value.retryAction)

        repository.startResults += Outcome.Success(SessionStart("s1", "Hi there!", null))
        viewModel.retry()

        assertEquals(Phase.Active, viewModel.state.value.phase)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `holding and releasing the talk button sends the turn and shows corrections`() {
        startActiveSession()
        repository.turnResults += Outcome.Success(turn)

        viewModel.onTalkPressed()
        assertTrue(viewModel.state.value.isRecording)
        viewModel.onTalkReleased()

        val state = viewModel.state.value
        assertFalse(state.isRecording)
        assertFalse(state.isSending)
        val learner = state.messages[1] as ChatMessage.Learner
        assertEquals("I goed to office", learner.transcript)
        assertEquals(turn.corrections, learner.corrections)
        assertEquals("Which office?", (state.messages[2] as ChatMessage.Tutor).text)
        assertEquals(listOf(greetingAudio, replyAudio), player.played)
        assertFalse("the sent recording is deleted", repository.sentFiles.single().exists())
    }

    @Test
    fun `cancel and end gives up on a pending reply and ends the session`() {
        startActiveSession()
        repository.turnGate = CompletableDeferred()
        repository.turnResults += Outcome.Success(turn)
        speak()
        assertTrue(viewModel.state.value.isSending)
        viewModel.endSession()
        assertEquals("a plain end is ignored while a reply is pending", Phase.Active, viewModel.state.value.phase)

        repository.endResults += Outcome.Success(summary)
        viewModel.cancelTurnAndEnd()
        repository.turnGate?.complete(Unit)

        val state = viewModel.state.value
        assertEquals(Phase.Ended, state.phase)
        assertFalse(state.isSending)
        assertEquals("the late reply is not added", 1, state.messages.size)
    }

    @Test
    fun `the session timer starts with the greeting and stops when the session ends`() {
        assertNull(viewModel.state.value.timerStartMillis)
        startActiveSession()
        assertNotNull(viewModel.state.value.timerStartMillis)
        assertNull(viewModel.state.value.frozenElapsedMillis)

        repository.endResults += Outcome.Success(summary)
        viewModel.endSession()

        assertNotNull(viewModel.state.value.frozenElapsedMillis)
    }

    @Test
    fun `the wait for a reply is timed from when it began and cleared when it ends`() {
        startActiveSession()
        repository.turnGate = CompletableDeferred()
        repository.turnResults += Outcome.Success(turn)
        speak()
        assertNotNull(viewModel.state.value.sendingSinceMillis)
        assertTrue(viewModel.state.value.isSending)

        repository.turnGate?.complete(Unit)

        assertNull(viewModel.state.value.sendingSinceMillis)
    }

    @Test
    fun `each new spoken turn gets its own idempotency key`() {
        startActiveSession()
        repository.turnResults += Outcome.Success(turn)
        repository.turnResults += Outcome.Success(turn)

        speak()
        speak()

        assertEquals(2, repository.sentKeys.size)
        assertTrue(repository.sentKeys[0] != repository.sentKeys[1])
    }

    @Test
    fun `a failed turn keeps the recording so retry sends the same audio`() {
        startActiveSession()
        repository.turnResults += Outcome.Failure(TutorError.Unavailable("Speech-to-text is down"))
        speak()

        val state = viewModel.state.value
        assertEquals(Phase.Active, state.phase)
        assertEquals(RetryAction.SendTurn, state.retryAction)
        val firstAttempt = repository.sentFiles.single()
        assertTrue(firstAttempt.exists())

        repository.turnResults += Outcome.Success(turn)
        viewModel.retry()

        assertSame(firstAttempt, repository.sentFiles[1])
        assertEquals("a retry of the same turn reuses the key", repository.sentKeys[0], repository.sentKeys[1])
        assertEquals(3, viewModel.state.value.messages.size)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `no speech is reported without a retry`() {
        startActiveSession()
        repository.turnResults += Outcome.Failure(TutorError.NoSpeech("No speech heard"))
        speak()

        val state = viewModel.state.value
        assertEquals(TutorError.NoSpeech("No speech heard"), state.error)
        assertNull(state.retryAction)
        assertTrue(state.canTalk)
        assertFalse(repository.sentFiles.single().exists())
    }

    @Test
    fun `a very short press is not sent`() {
        startActiveSession()
        recorder.nextDurationMillis = 100

        speak()

        assertEquals(Notice.TooShort, viewModel.state.value.notice)
        assertTrue(repository.sentFiles.isEmpty())
        assertTrue(viewModel.state.value.canTalk)
    }

    @Test
    fun `a tap starts a recording that stays on until the next tap sends it`() {
        startActiveSession()
        repository.turnResults += Outcome.Success(turn)

        viewModel.onTalkPressed()
        viewModel.onTapModeStarted()

        assertTrue(viewModel.state.value.isRecording)
        assertTrue(viewModel.state.value.tapMode)

        viewModel.onTalkReleased()

        assertFalse(viewModel.state.value.tapMode)
        assertEquals(1, repository.sentFiles.size)
    }

    @Test
    fun `cancelling a recording sends nothing and returns to idle`() {
        startActiveSession()
        viewModel.onTalkPressed()
        viewModel.onTapModeStarted()

        viewModel.onTalkCancelled()

        val state = viewModel.state.value
        assertFalse(state.isRecording)
        assertFalse(state.tapMode)
        assertEquals(Notice.Cancelled, state.notice)
        assertTrue(repository.sentFiles.isEmpty())
        assertTrue(state.canTalk)
    }

    @Test
    fun `leaving the app throws a recording away`() {
        startActiveSession()
        viewModel.onTalkPressed()
        viewModel.onTapModeStarted()

        viewModel.onAppStopped()

        assertFalse(viewModel.state.value.isRecording)
        assertFalse(recorder.isRecording)
        assertTrue(repository.sentFiles.isEmpty())
    }

    @Test
    fun `cancel does nothing when nothing is recording`() {
        startActiveSession()

        viewModel.onTalkCancelled()

        assertNull(viewModel.state.value.notice)
    }

    @Test
    fun `an unavailable microphone shows a notice`() {
        startActiveSession()
        recorder.available = false

        viewModel.onTalkPressed()

        assertFalse(viewModel.state.value.isRecording)
        assertEquals(Notice.MicUnavailable, viewModel.state.value.notice)
    }

    @Test
    fun `denying the microphone permission shows a notice`() {
        viewModel.onMicPermissionResult(granted = false)
        assertEquals(Notice.MicPermissionDenied, viewModel.state.value.notice)

        viewModel.onMicPermissionResult(granted = true)
        assertNull(viewModel.state.value.notice)
    }

    @Test
    fun `talking is ignored before a session starts`() {
        viewModel.onTalkPressed()

        assertFalse(recorder.isRecording)
        assertFalse(viewModel.state.value.isRecording)
    }

    @Test
    fun `ending the session shows the summary`() {
        startActiveSession()
        repository.endResults += Outcome.Success(summary)

        viewModel.endSession()

        assertEquals(Phase.Ended, viewModel.state.value.phase)
        assertEquals(summary, viewModel.state.value.summary)
    }

    @Test
    fun `a failed end keeps the session open and can be retried`() {
        startActiveSession()
        repository.endResults += Outcome.Failure(TutorError.Timeout)
        viewModel.endSession()

        assertEquals(Phase.Active, viewModel.state.value.phase)
        assertEquals(RetryAction.EndSession, viewModel.state.value.retryAction)

        repository.endResults += Outcome.Success(summary)
        viewModel.retry()

        assertEquals(Phase.Ended, viewModel.state.value.phase)
    }

    @Test
    fun `a session that is gone on the server goes back to the start`() {
        startActiveSession()
        repository.turnResults += Outcome.Failure(TutorError.SessionGone)
        speak()

        assertEquals(Phase.Idle, viewModel.state.value.phase)
        assertNull(viewModel.state.value.retryAction)
    }

    @Test
    fun `a reply that starts playing reports its first sound once, with the session and turn ids`() {
        startActiveSession()
        repository.turnResults += Outcome.Success(turn)

        speak()

        val (session, turnId, millis) = repository.firstSounds.single()
        assertEquals("s1", session)
        assertEquals(7, turnId)
        assertTrue(millis >= 0)
    }

    @Test
    fun `a failed turn and the greeting report no first sound`() {
        startActiveSession()
        repository.turnResults += Outcome.Failure(TutorError.Network)

        speak()

        assertTrue(repository.firstSounds.isEmpty())
    }

    @Test
    fun `replaying a reply does not report a first sound again`() {
        startActiveSession()
        repository.turnResults += Outcome.Success(turn)
        speak()
        val messages = viewModel.state.value.messages

        viewModel.replay(messages.last().id)

        assertEquals(1, repository.firstSounds.size)
    }

    @Test
    fun `a streamed reply plays its sentences in order and reports the first sound once`() {
        val first = ReplyAudio(byteArrayOf(11), "mp3")
        val second = ReplyAudio(byteArrayOf(12), "mp3")
        startActiveSession()
        repository.turnResults += Outcome.Success(turn.copy(audio = null, chunks = flowOf(first, second)))

        speak()

        assertEquals(listOf(greetingAudio, first, second), player.played)
        assertEquals(
            "Which office?",
            (
                viewModel.state.value.messages
                    .last() as ChatMessage.Tutor
            ).text,
        )
        assertEquals(1, repository.firstSounds.size)
        assertNull(viewModel.state.value.playingMessageId)
    }

    @Test
    fun `replaying a streamed reply plays all its sentences as one file`() {
        startActiveSession()
        repository.turnResults +=
            Outcome.Success(
                turn.copy(
                    audio = null,
                    chunks = flowOf(ReplyAudio(byteArrayOf(11), "mp3"), ReplyAudio(byteArrayOf(12), "mp3")),
                ),
            )
        speak()
        val replyId =
            viewModel.state.value.messages
                .last()
                .id

        viewModel.replay(replyId)

        assertEquals(
            listOf<Byte>(11, 12),
            player.played
                .last()
                .bytes
                .toList(),
        )
        assertEquals(1, repository.firstSounds.size)
    }

    @Test
    fun `a streamed reply with no audio still shows its text`() {
        startActiveSession()
        repository.turnResults += Outcome.Success(turn.copy(audio = null, chunks = emptyFlow()))

        speak()

        assertEquals(
            "Which office?",
            (
                viewModel.state.value.messages
                    .last() as ChatMessage.Tutor
            ).text,
        )
        assertEquals(listOf(greetingAudio), player.played)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `a streamed reply closes its connection when it ends, and when it is cut before it ran`() {
        var closed = 0
        startActiveSession()
        repository.turnResults +=
            Outcome.Success(turn.copy(audio = null, chunks = flowOf(replyAudio), release = { closed++ }))
        speak()
        assertEquals(1, closed)

        repository.turnResults +=
            Outcome.Success(turn.copy(audio = null, chunks = flow { awaitCancellation() }, release = { closed++ }))
        speak()
        assertEquals(1, closed)
        viewModel.replay(
            viewModel.state.value.messages
                .first()
                .id,
        )

        assertEquals(2, closed)
    }

    @Test
    fun `replay after playback was cut short plays the sentences that were downloaded`() {
        val first = ReplyAudio(byteArrayOf(11), "mp3")
        startActiveSession()
        repository.turnResults +=
            Outcome.Success(
                turn.copy(
                    audio = null,
                    chunks =
                        flow {
                            emit(first)
                            awaitCancellation()
                        },
                ),
            )
        speak()
        val replyId =
            viewModel.state.value.messages
                .last()
                .id
        viewModel.replay(
            viewModel.state.value.messages
                .first()
                .id,
        )

        viewModel.replay(replyId)

        assertEquals(
            listOf<Byte>(11),
            player.played
                .last()
                .bytes
                .toList(),
        )
    }

    private fun earlyTurn(later: CompletableDeferred<Outcome<TurnResult>>) =
        turn.copy(
            transcript = "",
            reply = "",
            corrections = emptyList(),
            audio = null,
            chunks = flowOf(replyAudio),
            textLater = later,
        )

    @Test
    fun `a session starts with the chosen length and the timer counts down from it`() {
        sessionLength.minutes = 5
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi there!", greetingAudio, minutes = 5))

        viewModel.startSession()

        assertEquals(listOf<Int?>(5), repository.startMinutes)
        assertEquals(5, viewModel.state.value.minutes)
    }

    @Test
    fun `a goodbye reply is heard before the session is asked to end, and talking again keeps it going`() {
        startActiveSession()
        repository.turnResults += Outcome.Success(turn.copy(endSession = true))

        speak()

        assertTrue(viewModel.state.value.endsAfterReply)
        assertTrue(viewModel.state.value.goodbyeHeard)

        viewModel.onTalkPressed()

        assertFalse(viewModel.state.value.endsAfterReply)
        assertFalse(viewModel.state.value.goodbyeHeard)
    }

    @Test
    fun `keep practising drops a goodbye`() {
        startActiveSession()
        repository.turnResults += Outcome.Success(turn.copy(endSession = true))
        speak()

        viewModel.keepPractising()

        assertFalse(viewModel.state.value.goodbyeHeard)
        assertEquals(Phase.Active, viewModel.state.value.phase)
    }

    @Test
    fun `an ordinary reply is no goodbye`() {
        startActiveSession()
        repository.turnResults += Outcome.Success(turn)

        speak()

        assertFalse(viewModel.state.value.goodbyeHeard)
    }

    @Test
    fun `an early goodbye is known when its turn line arrives`() {
        val later = CompletableDeferred<Outcome<TurnResult>>()
        startActiveSession()
        repository.turnResults += Outcome.Success(earlyTurn(later))
        speak()
        assertFalse(viewModel.state.value.endsAfterReply)

        later.complete(Outcome.Success(turn.copy(chunks = null, endSession = true)))

        assertTrue(viewModel.state.value.goodbyeHeard)
    }

    @Test
    fun `an early reply plays at once and the text follows with the turn`() {
        val later = CompletableDeferred<Outcome<TurnResult>>()
        startActiveSession()
        repository.turnResults += Outcome.Success(earlyTurn(later))

        speak()

        assertEquals(listOf(greetingAudio, replyAudio), player.played)
        assertEquals(1, viewModel.state.value.messages.size)
        assertTrue(repository.firstSounds.isEmpty())

        later.complete(Outcome.Success(turn.copy(chunks = null)))

        val messages = viewModel.state.value.messages
        assertEquals("Which office?", (messages.last() as ChatMessage.Tutor).text)
        assertEquals("I goed to office", (messages[1] as ChatMessage.Learner).transcript)
        assertEquals(7, repository.firstSounds.single().second)
        assertNull(viewModel.state.value.sendingSinceMillis)
    }

    @Test
    fun `an early reply whose text arrives during the sound keeps its text and offers replay`() {
        val later = CompletableDeferred<Outcome<TurnResult>>()
        val soundEnds = CompletableDeferred<Unit>()
        startActiveSession()
        repository.turnResults +=
            Outcome.Success(earlyTurn(later).copy(chunks = flow { emit(replyAudio).also { soundEnds.await() } }))
        speak()

        later.complete(Outcome.Success(turn.copy(chunks = null)))
        soundEnds.complete(Unit)

        val state = viewModel.state.value
        val tutor = state.messages.last() as ChatMessage.Tutor
        assertEquals("Which office?", tutor.text)
        assertNull(state.liveText)
        assertNull(state.playingMessageId)
        assertNotNull(tutor.audio)
    }

    @Test
    fun `stopping the sound of an early reply does not lose its text`() {
        val later = CompletableDeferred<Outcome<TurnResult>>()
        startActiveSession()
        repository.turnResults += Outcome.Success(earlyTurn(later).copy(chunks = flow { awaitCancellation() }))
        speak()

        viewModel.replay(
            viewModel.state.value.messages
                .first()
                .id,
        )
        later.complete(Outcome.Success(turn.copy(chunks = null)))

        val state = viewModel.state.value
        assertNull(state.error)
        assertEquals("Which office?", (state.messages.last() as ChatMessage.Tutor).text)
    }

    @Test
    fun `an early reply that fails after the sound shows the error and can be retried`() {
        val later = CompletableDeferred<Outcome<TurnResult>>()
        startActiveSession()
        repository.turnResults += Outcome.Success(earlyTurn(later))
        speak()

        later.complete(Outcome.Failure(TutorError.Server(0, null)))

        val state = viewModel.state.value
        assertEquals(TutorError.Server(0, null), state.error)
        assertEquals(1, state.messages.size)
        assertEquals(1, repository.sentFiles.size)
        assertTrue(repository.firstSounds.isEmpty())
    }

    @Test
    fun `replay plays the tutor's audio again`() {
        startActiveSession()
        val greetingId =
            viewModel.state.value.messages
                .first()
                .id

        viewModel.replay(greetingId)

        assertEquals(listOf(greetingAudio, greetingAudio), player.played)
        assertNull(viewModel.state.value.playingMessageId)
    }

    @Test
    fun `keeps the whole conversation, oldest first, with the latest question in focus`() {
        startActiveSession()
        repository.turnResults += Outcome.Success(turn)
        speak()
        repository.turnResults += Outcome.Success(turn.copy(transcript = "Second", reply = "Third?"))
        speak()

        val state = viewModel.state.value
        assertEquals("Third?", state.question?.text)
        assertEquals(
            listOf("Hi there!", "I goed to office", "Which office?", "Second", "Third?"),
            state.messages.map(::textOf),
        )
    }

    private fun textOf(message: ChatMessage) =
        when (message) {
            is ChatMessage.Tutor -> message.text
            is ChatMessage.Learner -> message.transcript
            is ChatMessage.TopicChange -> message.topic
        }
}
