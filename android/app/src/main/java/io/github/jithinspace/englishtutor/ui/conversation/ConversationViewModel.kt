package io.github.jithinspace.englishtutor.ui.conversation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.audio.NoSummaryVoice
import io.github.jithinspace.englishtutor.audio.Player
import io.github.jithinspace.englishtutor.audio.Recorder
import io.github.jithinspace.englishtutor.audio.Recording
import io.github.jithinspace.englishtutor.audio.SummaryVoice
import io.github.jithinspace.englishtutor.data.Correction
import io.github.jithinspace.englishtutor.data.LilyAction
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.SummaryStatus
import io.github.jithinspace.englishtutor.data.TurnResult
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.TutorRepository
import io.github.jithinspace.englishtutor.data.isRetryable
import io.github.jithinspace.englishtutor.data.joined
import io.github.jithinspace.englishtutor.data.settings.SessionLength
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import io.github.jithinspace.englishtutor.data.summary.SummarySource
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

// One function per thing the learner can do; splitting them would hide the list. The services come by injection.
@Suppress("TooManyFunctions", "LongParameterList")
@HiltViewModel
class ConversationViewModel
    @Inject
    constructor(
        private val repository: TutorRepository,
        private val recorder: Recorder,
        private val player: Player,
        settings: SettingsRepository,
        private val sessionLength: SessionLength,
        private val summarySource: SummarySource,
        private val summaryVoice: SummaryVoice = NoSummaryVoice,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ConversationUiState())
        val state: StateFlow<ConversationUiState> = _state.asStateFlow()

        /** Microphone loudness for the orb. */
        val micLevel: StateFlow<Float> get() = recorder.level

        /** Loudness of Lily's own audio for her face. */
        val replyLevel: StateFlow<Float> get() = player.level

        /** Where Lily's sound is (ms into the sentence), for the word that is tinted. */
        val replyPosition: StateFlow<Int> get() = player.position

        private var sessionId: String? = null

        /** The talk that is open or just ended (the Preparing page keeps it for Progress). */
        val currentSessionId: String? get() = sessionId
        private var pendingRecording: Recording? = null
        private var pendingKey = UUID.randomUUID().toString()
        private var playJob: Job? = null
        private var turnJob: Job? = null
        private var summaryJob: Job? = null
        private var textJob: Job? = null
        private var startJob: Job? = null
        private var nextMessageId = 0L
        private var requestedTopic: String? = null
        private var requestedSuggestion: String? = null
        private var requestedContinue: String? = null

        init {
            viewModelScope.launch {
                settings.isConfigured.collect { configured -> _state.update { it.copy(isConfigured = configured) } }
            }
        }

        /**
         * Starts a session on [topic] the learner chose, or on one the tutor picks when it is null. A [suggestionId]
         * (the learner tapped Lily's suggestion) is sent along; the server may not take it and start a normal session.
         */
        fun startSession(
            topic: String? = null,
            suggestionId: String? = null,
            continueSessionId: String? = null,
        ) {
            val phase = _state.value.phase
            if (phase != Phase.Idle && phase != Phase.Ended) return
            sessionId = null
            textJob?.cancel()
            requestedTopic = topic
            requestedSuggestion = suggestionId
            requestedContinue = continueSessionId
            _state.value = ConversationUiState(isConfigured = _state.value.isConfigured, phase = Phase.Starting)
            launchStart(topic, suggestionId, continueSessionId)
        }

        private fun launchStart(
            topic: String?,
            suggestionId: String?,
            continueSessionId: String?,
        ) {
            startJob?.cancel()
            startJob =
                viewModelScope.launch {
                    val slow =
                        launch {
                            delay(START_SLOW_MILLIS)
                            _state.update { if (it.phase == Phase.Starting) it.copy(startSlow = true) else it }
                        }
                    // The timer shows this length quietly from the first frame; it counts once her words begin.
                    val minutes = sessionLength.current()
                    _state.update { if (it.phase == Phase.Starting) it.copy(minutes = minutes) else it }
                    val result =
                        repository.startSession(
                            topic,
                            minutes,
                            suggestionId,
                            continueSessionId,
                        )
                    slow.cancel()
                    when (result) {
                        is Outcome.Success -> started(result.value)
                        is Outcome.Failure -> fail(result.error, RetryAction.StartSession, Phase.Idle)
                    }
                }
        }

        private fun started(session: SessionStart) {
            sessionId = session.sessionId
            val greeting = ChatMessage.Tutor(nextMessageId++, session.greeting, session.audio)
            _state.update {
                it.copy(
                    phase = Phase.Active,
                    messages = listOf(greeting),
                    timerStartMillis = monotonicMillis(),
                    topic = session.topic,
                    tutorName = session.tutorName,
                    minutes = session.minutes,
                    startSlow = false,
                    resumed = requestedContinue != null,
                )
            }
            play(greeting)
        }

        /**
         * "Cancel" while the session is starting: works at once and starts nothing. A start that already answered
         * cannot be cancelled this way (the learner then ends the session as usual). Returns true when it was.
         */
        fun cancelStart(): Boolean {
            if (_state.value.phase != Phase.Starting) return false
            startJob?.cancel()
            startJob = null
            sessionId = null
            _state.value = ConversationUiState(isConfigured = _state.value.isConfigured)
            return true
        }

        /** "Try again" after a slow start: the same start call once more. */
        fun retryStart() {
            if (_state.value.phase != Phase.Starting) return
            _state.update { it.copy(startSlow = false) }
            launchStart(requestedTopic, requestedSuggestion, requestedContinue)
        }

        /** "Another topic": the transcript stays, a divider marks the change, and the tutor asks about it. */
        fun changeTopic(topic: String) {
            val id = sessionId ?: return
            if (!_state.value.canChangeTopic) return
            stopPlayback()
            _state.update { it.copy(changingTopic = true, topicFailed = null) }
            viewModelScope.launch {
                when (val result = repository.changeTopic(id, topic)) {
                    is Outcome.Success -> {
                        val change = result.value
                        val tutor = ChatMessage.Tutor(nextMessageId++, change.reply, change.audio)
                        _state.update {
                            val divider = ChatMessage.TopicChange(nextMessageId++, change.topic)
                            it.copy(
                                changingTopic = false,
                                topic = change.topic,
                                messages = it.messages + divider + tutor,
                            )
                        }
                        play(tutor)
                    }
                    is Outcome.Failure -> _state.update { it.copy(changingTopic = false, topicFailed = topic) }
                }
            }
        }

        fun onTalkPressed() {
            if (!_state.value.canTalk || _state.value.isRecording) return
            stopPlayback()
            discardPending()
            if (recorder.start()) {
                _state.update {
                    it.copy(
                        isRecording = true,
                        endsAfterReply = false,
                        liveText = null,
                        notice = null,
                        error = null,
                        retryAction = null,
                        topicFailed = null,
                    )
                }
            } else {
                _state.update { it.copy(notice = Notice.MicUnavailable) }
            }
        }

        /** A short tap started the recording: it stays on until the next tap sends it, or Cancel discards it. */
        fun onTapModeStarted() {
            if (_state.value.isRecording) _state.update { it.copy(tapMode = true) }
        }

        /** The app left the screen: a recording is thrown away rather than kept running in the background. */
        fun onAppStopped() = onTalkCancelled()

        /** Throws the recording away without sending anything (Cancel in tap mode, a slide away in hold mode). */
        fun onTalkCancelled() {
            if (!_state.value.isRecording) return
            recorder.cancel()
            _state.update { it.copy(isRecording = false, tapMode = false, notice = Notice.Cancelled) }
        }

        fun onTalkReleased() {
            if (!_state.value.isRecording) return
            // Busy until the file is finished, so a quick second press cannot start a new recording.
            _state.update { it.copy(isRecording = false, tapMode = false, sendingSinceMillis = monotonicMillis()) }
            turnJob =
                viewModelScope.launch {
                    val recording = recorder.stop()
                    if (recording == null) {
                        _state.update { it.copy(sendingSinceMillis = null) }
                    } else if (recording.durationMillis < MIN_TURN_MILLIS) {
                        recording.file.delete()
                        _state.update { it.copy(sendingSinceMillis = null, notice = Notice.TooShort) }
                    } else {
                        sendTurn(recording)
                    }
                }
        }

        fun onMicPermissionResult(granted: Boolean) {
            _state.update { it.copy(notice = if (granted) null else Notice.MicPermissionDenied) }
        }

        fun endSession() {
            val id = sessionId ?: return
            if (_state.value.phase != Phase.Active || _state.value.isSending) return
            if (_state.value.isRecording) recorder.cancel()
            stopPlayback()
            discardPending()
            _state.update {
                it.copy(
                    phase = Phase.Ending,
                    isRecording = false,
                    tapMode = false,
                    error = null,
                    retryAction = null,
                    frozenElapsedMillis = it.timerStartMillis?.let { start -> monotonicMillis() - start },
                )
            }
            summaryJob =
                viewModelScope.launch {
                    when (val ended = summarySource.endInBackground(id)) {
                        is Outcome.Success -> waitForSummary(id)
                        // The talk was closed already (the 202 was lost on its way back): the summary is being made.
                        is Outcome.Failure ->
                            if (ended.error == TutorError.SessionGone) {
                                waitForSummary(id)
                            } else {
                                fail(ended.error, RetryAction.EndSession, Phase.Active)
                            }
                    }
                }
        }

        /**
         * The talk is closed and the summary is being prepared (#291): ask every [SUMMARY_POLL_MILLIS]. After
         * [SUMMARY_SLOW_MILLIS] the page says it takes longer than usual (it keeps asking); a failed preparation, or
         * several answers in a row that did not come, shows "Try again".
         */
        private suspend fun waitForSummary(id: String) {
            val started = monotonicMillis()
            var misses = 0
            while (true) {
                when (val answer = summarySource.status(id)) {
                    is Outcome.Success ->
                        when (val status = answer.value) {
                            is SummaryStatus.Ready -> {
                                // The page stays on "Preparing" until her first line is loaded (at most 4 s).
                                summaryVoice.ready(status.summary.shownLines.map { it.text })

                                _state.update {
                                    it.copy(phase = Phase.Ended, summary = status.summary, summarySessionId = id)
                                }
                                loadWeek()
                                return
                            }
                            SummaryStatus.Failed -> {
                                _state.update { it.copy(summaryFailed = true) }
                                return
                            }
                            SummaryStatus.Pending -> misses = 0
                        }
                    is Outcome.Failure -> {
                        misses++
                        if (misses >= SUMMARY_MAX_MISSES) {
                            _state.update { it.copy(summaryFailed = true) }
                            return
                        }
                    }
                }
                val waited = monotonicMillis() - started
                if (waited >= SUMMARY_SLOW_MILLIS) _state.update { it.copy(summarySlow = true) }
                if (waited >= SUMMARY_LONG_MILLIS) _state.update { it.copy(summaryLong = true) }
                delay(SUMMARY_POLL_MILLIS)
            }
        }

        /** "Try again" on the preparing page: asks the server to prepare it once more, then waits as before. */
        fun retrySummary() {
            val id = sessionId ?: return
            _state.update { it.copy(summaryFailed = false, summarySlow = false, summaryLong = false) }
            summaryJob?.cancel()
            summaryJob =
                viewModelScope.launch {
                    // A refused retry (409: it is not failed) means the summary is pending or ready: ask for it again.
                    summarySource.retry(id)
                    waitForSummary(id)
                }
        }

        /** The week card on the Summary: a failure just leaves it out. */
        private fun loadWeek() {
            viewModelScope.launch {
                val stats = (repository.stats() as? Outcome.Success)?.value ?: return@launch
                _state.update { it.copy(week = stats.last7Days) }
            }
        }

        /**
         * Leaves a talk in which the learner has said nothing: no summary is asked for (it would cost a model call for
         * nothing). The empty talk stays open on the server until it closes it by itself.
         */
        fun leaveEmpty() {
            stopPlayback()
            turnJob?.cancel()
            turnJob = null
            discardPending()
            if (_state.value.isRecording) recorder.cancel()
            sessionId = null
            _state.value = ConversationUiState(isConfigured = _state.value.isConfigured)
        }

        /** Gives up on a reply that is taking too long and ends the session (the "Cancel and end" path). */
        fun cancelTurnAndEnd() {
            turnJob?.cancel()
            turnJob = null
            discardPending()
            _state.update { it.copy(sendingSinceMillis = null, slowNetwork = false) }
            endSession()
        }

        fun retry() {
            when (_state.value.retryAction) {
                RetryAction.StartSession -> startSession(requestedTopic, requestedSuggestion, requestedContinue)
                RetryAction.SendTurn ->
                    pendingRecording?.let { recording ->
                        turnJob = viewModelScope.launch { sendTurn(recording) }
                    }
                RetryAction.EndSession -> endSession()
                RetryAction.ExtendSession -> extendSession()
                null -> Unit
            }
        }

        fun dismissError() {
            discardPending()
            _state.update { it.copy(error = null, retryAction = null) }
        }

        fun dismissNotice() {
            _state.update { it.copy(notice = null) }
        }

        /** "Not for me" on the wording tip: it goes at once; the server keeps it away (#265). */
        fun dismissTip(kind: String) {
            _state.update { it.copy(tipAnswer = TipAnswer.Dismissed, tipProblem = false) }
            viewModelScope.launch { repository.dismissTip(kind) }
        }

        /** "Practise this": the plan gets a step of kind tone; the card says so when the server took it. */
        fun practiseTip(kind: String) {
            viewModelScope.launch {
                when (repository.practiseTip(kind)) {
                    is Outcome.Success ->
                        _state.update {
                            it.copy(
                                tipAnswer = TipAnswer.Practising,
                                tipProblem = false,
                            )
                        }
                    is Outcome.Failure -> _state.update { it.copy(tipProblem = true) }
                }
            }
        }

        /** Lily stops at once, for example when the learner taps End session (#293). */
        fun stopSpeaking() = stopPlayback()

        /** "Keep practising" on Lily's goodbye: the session goes on. */
        fun keepPractising() {
            _state.update { it.copy(endsAfterReply = false, timeUp = false) }
        }

        /** "Keep going: 5 more minutes" on the time-is-up card (#188); asks once, the server refuses a second time. */
        fun extendSession() {
            val id = sessionId ?: return
            if (_state.value.phase != Phase.Active) return
            viewModelScope.launch {
                when (val result = repository.extendSession(id)) {
                    is Outcome.Success ->
                        _state.update {
                            it.copy(
                                extraMinutes = it.extraMinutes + result.value.extensionMinutes,
                                endsAfterReply = false,
                                timeUp = false,
                                error = null,
                                retryAction = null,
                            )
                        }
                    // Not offered any more (already used, or no limit): finish with the summary.
                    is Outcome.Failure ->
                        if (result.error ==
                            TutorError.ExtendRefused
                        ) {
                            endSession()
                        } else {
                            fail(result.error, RetryAction.ExtendSession, Phase.Active)
                        }
                }
            }
        }

        fun replay(messageId: Long) {
            val message = _state.value.messages.find { it.id == messageId } as? ChatMessage.Tutor ?: return
            play(message)
        }

        override fun onCleared() {
            recorder.cancel()
            discardPending()
        }

        private suspend fun sendTurn(recording: Recording) {
            val id = sessionId ?: return
            // One key per spoken turn: a retry of the same recording reuses it, a new recording gets a new one.
            if (pendingRecording !== recording) pendingKey = UUID.randomUUID().toString()
            val sentAtMillis = monotonicMillis()
            pendingRecording = recording
            _state.update {
                it.copy(
                    sendingSinceMillis = it.sendingSinceMillis ?: monotonicMillis(),
                    error = null,
                    retryAction = null,
                    slowNetwork = false,
                )
            }
            val slowHint =
                viewModelScope.launch {
                    delay(SLOW_HINT_MILLIS)
                    _state.update { it.copy(slowNetwork = true) }
                }
            val result =
                try {
                    repository.sendTurn(id, recording.file, pendingKey)
                } finally {
                    slowHint.cancel()
                    _state.update { it.copy(slowNetwork = false) }
                }
            when (result) {
                is Outcome.Success -> {
                    val turn = result.value
                    val later = turn.textLater
                    if (later != null) {
                        playEarly(turn, later, id, sentAtMillis)
                        return
                    }
                    discardPending()
                    val learner = ChatMessage.Learner(nextMessageId++, turn.transcript, turn.corrections)
                    val tutor = ChatMessage.Tutor(nextMessageId++, turn.reply, turn.audio)
                    _state.update {
                        it
                            .copy(
                                sendingSinceMillis = null,
                                messages = it.messages + learner + tutor,
                                endsAfterReply = turn.endSession,
                                timeUp = timeIsUp(it, turn.endSession),
                            ).withAction(turn)
                    }
                    val onStarted: () -> Unit = {
                        viewModelScope.reportFirstSound(
                            repository,
                            id,
                            turn.turnId,
                            sentAtMillis,
                        )
                    }
                    play(tutor, turn.chunks, onStarted, turn.release)
                }
                is Outcome.Failure -> fail(result.error, RetryAction.SendTurn, turnFailurePhase(result.error))
            }
        }

        /**
         * An early reply (ADR 0005, phase 2): the sound starts first and the text follows with the `turn` line. The
         * recording stays until then, because a tutor failure after the first sentence means nothing was saved.
         */
        private fun playEarly(
            turn: TurnResult,
            later: Deferred<Outcome<TurnResult>>,
            sessionId: String,
            sentAtMillis: Long,
        ) {
            val tutorId = nextMessageId++
            // The learner's words arrive before any sound: show them at once, not under the old question later.
            val heard =
                turn.heard?.takeIf { it.isNotBlank() }?.let {
                    ChatMessage.Learner(
                        nextMessageId++,
                        it,
                        emptyList(),
                    )
                }
            if (heard != null) _state.update { it.copy(messages = it.messages + heard) }
            val timing = EarlyFirstSound(viewModelScope, repository, sessionId, sentAtMillis)
            play(ChatMessage.Tutor(tutorId, "", null), turn.chunks, timing::soundStarted, turn.release)
            textJob =
                viewModelScope.launch {
                    when (val text = later.await()) {
                        is Outcome.Success -> {
                            discardPending()
                            val shown = text.value
                            val learner =
                                ChatMessage.Learner(heard?.id ?: nextMessageId++, shown.transcript, shown.corrections)
                            val tutor = ChatMessage.Tutor(tutorId, shown.reply, null)
                            _state.update {
                                it
                                    .copy(
                                        sendingSinceMillis = null,
                                        messages = it.messages.filterNot { m -> m.id == heard?.id } + learner + tutor,
                                        liveText = if (it.playingMessageId != null) it.liveText else null,
                                        endsAfterReply = shown.endSession,
                                        timeUp = timeIsUp(it, shown.endSession),
                                    ).withAction(shown)
                            }
                            timing.turnKnown(shown.turnId)
                        }
                        is Outcome.Failure -> {
                            stopPlayback()
                            // Nothing was saved: take the provisional words back, the retry sends the recording again.
                            if (heard !=
                                null
                            ) {
                                _state.update {
                                    it.copy(
                                        messages =
                                            it.messages.filterNot { m ->
                                                m.id == heard.id
                                            },
                                    )
                                }
                            }
                            fail(text.error, RetryAction.SendTurn, turnFailurePhase(text.error))
                        }
                    }
                }
        }

        /** The learner dismissed Lily's shortcut, or used it. */
        fun clearActionChip() = _state.update { it.copy(actionChip = null) }

        private fun fail(
            error: TutorError,
            action: RetryAction,
            phase: Phase,
        ) {
            if (error == TutorError.SessionTooLong) {
                // A forgotten session: the server stopped it, the summary is still there. A kind line, not an error.
                discardPending()
                _state.update { it.copy(sendingSinceMillis = null, liveText = null, notice = Notice.TooLong) }
                endSession()
                return
            }
            // A turn that cannot be retried gives up its recording.
            if (action == RetryAction.SendTurn && !error.isRetryable) discardPending()
            _state.update {
                it.copy(
                    sendingSinceMillis = null,
                    liveText = null,
                    phase = phase,
                    error = error,
                    retryAction = action.takeIf { error.isRetryable },
                    // A session that is open again keeps counting.
                    frozenElapsedMillis = if (phase == Phase.Active) null else it.frozenElapsedMillis,
                )
            }
        }

        /**
         * Plays the reply: one file, or the sentences of a streamed reply back to back ([chunks]). The flow is
         * buffered, so the next sentence keeps downloading while one is playing. When a streamed reply ends, its
         * sentences become the message's audio for "replay".
         */
        private fun play(
            message: ChatMessage.Tutor,
            chunks: Flow<ReplyAudio>? = null,
            onStarted: () -> Unit = {},
            release: () -> Unit = {},
        ) {
            val sentences = chunks ?: message.audio?.let { flowOf(it) } ?: return
            stopPlayback()
            playJob =
                viewModelScope.launch {
                    _state.update { it.copy(playingMessageId = message.id) }
                    val heard = mutableListOf<ReplyAudio>()
                    var started = false
                    var spoken = 0
                    try {
                        sentences.buffer(Channel.UNLIMITED).collect { sentence ->
                            // The "Mm-hm" clip is no part of the reply: not in "replay", not a sentence.
                            if (!sentence.ack) heard += sentence
                            val index = if (sentence.ack) spoken else spoken++
                            // Streamed replies show their words sentence by sentence, as each one starts to be heard.
                            val words = if (chunks != null) sentence.text ?: sentenceAt(message.text, index) else null
                            player.play(sentence) {
                                // The first sound that counts is the first real sentence, not the clip.
                                if (!started && !sentence.ack) onStarted()
                                if (!sentence.ack) started = true
                                if (words != null) {
                                    _state.update {
                                        it.copy(
                                            liveText = listOfNotNull(it.liveText, words).joinToString(" "),
                                            saying = SayingSentence(words, sentence.words),
                                        )
                                    }
                                }
                            }
                            _state.update { it.copy(saying = null) }
                        }
                    } finally {
                        // Also when playback was cut short: "replay" then plays the sentences that were downloaded.
                        val whole = heard.joined()
                        _state.update { state -> state.afterPlayback(message, whole) }
                    }
                }
            // A job cancelled before its first line never runs the flow, so the connection is closed here.
            playJob?.invokeOnCompletion { release() }
        }

        private fun stopPlayback() {
            playJob?.cancel()
            playJob = null
        }

        private fun discardPending() {
            pendingRecording?.file?.delete()
            pendingRecording = null
        }

        private companion object {
            fun turnFailurePhase(error: TutorError) = if (error == TutorError.SessionGone) Phase.Idle else Phase.Active

            const val MIN_TURN_MILLIS = 400L
            const val SLOW_HINT_MILLIS = 8_000L
            const val START_SLOW_MILLIS = 20_000L
        }
    }

/**
 * The state once the sound of [message] ended or was cut short. It looks at the message as it is in the list now:
 * an early reply's text may have arrived while the sound played, and must not be replaced by the blank copy.
 */
private fun ConversationUiState.afterPlayback(
    message: ChatMessage.Tutor,
    whole: ReplyAudio?,
): ConversationUiState {
    val current = messages.firstOrNull { it.id == message.id } as? ChatMessage.Tutor
    // An early reply has no text yet: keep the spoken words until the text arrives.
    val textStillMissing = (current ?: message).text.isBlank()
    return copy(
        liveText = liveText.takeIf { textStillMissing },
        saying = null,
        playingMessageId = playingMessageId.takeIf { it != message.id },
        messages =
            if (current != null && current.audio == null && whole != null) {
                messages.map { if (it.id == message.id) current.copy(audio = whole) else it }
            } else {
                messages
            },
    )
}

/**
 * What Lily's reply asks the app to do. A spoken yes that the server accepted only changes the topic line (the server
 * has switched already). Progress and plan become a tappable chip: the app never opens them alone. Everything else,
 * `change_plan` and words this app does not know included, does nothing here.
 */
internal fun ConversationUiState.withAction(turn: TurnResult): ConversationUiState =
    copy(wordsSaid = wordsSaid + turn.wordsSaid.map { it.lowercase() }).withChip(turn)

private fun ConversationUiState.withChip(turn: TurnResult): ConversationUiState =
    when (turn.action) {
        LilyAction.StartActivity, LilyAction.ResumeActivity ->
            copy(topic = turn.topic ?: topic, actionChip = null)
        LilyAction.ShowProgress -> copy(actionChip = ActionChip.Progress)
        LilyAction.ShowPlan -> copy(actionChip = ActionChip.Plan)
        LilyAction.ChangePlan, LilyAction.None -> copy(actionChip = null)
    }

/** The goodbye came with no time left on the clock: the session ran out, so "5 more minutes" is offered. */
internal fun timeIsUp(
    state: ConversationUiState,
    goodbye: Boolean,
    nowMillis: Long = monotonicMillis(),
): Boolean {
    val total = state.totalMinutes ?: return false
    val start = state.timerStartMillis ?: return false
    return goodbye && nowMillis - start >= total * MILLIS_PER_MINUTE
}

private const val MILLIS_PER_MINUTE = 60_000L
private const val SUMMARY_POLL_MILLIS = 2_000L
private const val SUMMARY_SLOW_MILLIS = 20_000L
private const val SUMMARY_LONG_MILLIS = 90_000L
private const val SUMMARY_MAX_MISSES = 5
