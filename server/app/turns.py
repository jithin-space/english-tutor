"""One learner turn: transcribe, ask the tutor, then save the whole exchange."""

import logging
import re
import uuid
import wave
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

from sqlalchemy.exc import IntegrityError

from . import metrics, practice, situations
from . import profile as learner_profile
from .coaching import coaching_note, rate_turn
from .corrections import tidy_corrections
from .opening import Offer, pending_note
from .schemas import Correction, Message, TutorTurn
from .store import Store
from .stt import Transcriber, UnreadableAudio
from .tutor import Tutor

log = logging.getLogger(__name__)

# Claude expects the conversation to start with the learner, so a neutral
# opening line goes before the tutor's greeting.
SESSION_OPENING = Message(role="learner", text="(The learner joins the session.)")


class InvalidAudio(ValueError):
    """The upload is not WAV, Ogg (Opus) or MP4 (AAC) audio."""


class NoSpeech(ValueError):
    """The recording held no recognisable speech."""


class UnreadableRecording(ValueError):
    """The recording is damaged or cut off (for example by a bad connection)."""


class TranscriptionFailed(RuntimeError):
    """Speech-to-text failed for a reason other than silence."""


@dataclass(frozen=True)
class TurnResult:
    turn_id: int
    transcript: str
    reply: str
    corrections: list[Correction]
    end_session: bool = False
    action: str = "none"
    topic: str | None = None
    words_said: list[str] = field(default_factory=list)  # today's words ticked by this turn


# MP4 brands for audio (and 3GPP). Video, HEIC and QuickTime files are not sent to the decoder.
_AUDIO_BRANDS = {b"M4A ", b"isom", b"iso2", b"mp41", b"mp42", b"3gp4", b"3gp5", b"3gp6"}


def audio_extension(data: bytes) -> str | None:
    """The file extension for audio we accept, from the file's first bytes, or None.

    WAV is the default. Ogg (Opus) and MP4 (AAC) are 7 to 10 times smaller, which matters on
    a slow network; faster-whisper decodes all three through PyAV, so no conversion is needed.
    """
    if data[:4] == b"RIFF" and data[8:12] == b"WAVE":
        return "wav"
    if data[:4] == b"OggS":
        return "ogg"
    if data[4:8] == b"ftyp" and data[8:12] in _AUDIO_BRANDS:
        return "m4a"
    return None


def save_audio(data_dir: Path, session_id: str, data: bytes) -> Path:
    """Stores the raw recording under a unique name for later analysis."""
    extension = audio_extension(data)
    if extension is None:
        raise InvalidAudio("Send a WAV, Ogg (Opus) or M4A (AAC) file")
    audio_dir = data_dir / "audio" / session_id
    audio_dir.mkdir(parents=True, exist_ok=True)
    path = audio_dir / f"{uuid.uuid4().hex}.{extension}"
    path.write_bytes(data)
    return path


MAX_ANSWER_MS = 10 * 60 * 1000  # a recording is at most this long; a larger value is a mistake


def audio_ms(path: Path) -> int | None:
    """How long a recording is, in milliseconds, or None when it cannot be told. Only this
    number is kept (consent notice 3, "how long each answer is"), never the audio."""
    try:
        if path.suffix == ".wav":
            with wave.open(str(path)) as wav:
                ms = round(1000 * wav.getnframes() / wav.getframerate())
        else:
            import av  # installed with faster-whisper

            with av.open(str(path)) as container:
                ms = round((container.duration or 0) / 1000)  # microseconds
    except Exception:  # an odd file just has no length; the turn is not affected
        return None
    return ms if 0 < ms <= MAX_ANSWER_MS else None


async def transcribe(transcriber: Transcriber, audio_path: Path) -> str:
    try:
        transcript = await transcriber.transcribe(audio_path)
    except UnreadableAudio as exc:
        audio_path.unlink(missing_ok=True)  # nothing to analyse later in a damaged file
        raise UnreadableRecording(
            "The recording could not be read. Please record it again."
        ) from exc
    except Exception as exc:
        log.exception("Speech-to-text failed for %s", audio_path.name)
        raise TranscriptionFailed("Speech recognition failed") from exc
    if not transcript.strip():
        raise NoSpeech("I couldn't hear any speech. Try again?")
    return transcript.strip()


def conversation_for_tutor(history: list[Message], learner_text: str) -> list[Message]:
    """The session so far plus the new learner message, starting with the learner."""
    messages = [*history, Message(role="learner", text=learner_text)]
    if messages[0].role == "tutor":
        messages.insert(0, SESSION_OPENING)
    return messages


_KEY = re.compile(r"[A-Za-z0-9_-]{8,64}")


def valid_idempotency_key(key: str) -> bool:
    return _KEY.fullmatch(key) is not None


def stored_turn(store: Store, session_id: str, key: str) -> TurnResult | None:
    """The answer already saved for this Idempotency-Key, if any."""
    found = store.find_exchange(session_id, key)
    if found is None:
        return None
    transcript, reply, corrections, turn_id, end_session = found
    return TurnResult(turn_id, transcript, reply, corrections, end_session)


@dataclass(frozen=True)
class TutorRequest:
    """What the tutor is asked for one turn, and what the saved turn needs afterwards."""

    history: list[Message]
    learner_notes: str
    coaching: str
    signals: Any
    session_id: str
    tutor_name: str
    style: str
    max_corrections: int
    topic: str | None
    situation: str | None = None  # the role-play card's prompt block, if any
    time_up: bool = False  # the length the learner chose is over: this reply is the goodbye
    offer: Offer | None = None  # Lily's offer, still waiting for the learner's answer
    practising: bool = False  # a practice of a repeated mistake runs in this talk (issue 202)

    def kwargs(self) -> dict[str, Any]:
        return {
            "session_id": self.session_id,
            "tutor_name": self.tutor_name,
            "style": self.style,
            "max_corrections": self.max_corrections,
            "topic": self.topic,
            "situation": self.situation,
        }


def situation_prompt(store: Store, session_id: str) -> str | None:
    """The role-play card's block for the tutor's prompt, when the session started from one."""
    situation_id = store.session_situation(session_id)
    found = situations.find(situations.current(), situation_id) if situation_id else None
    return situations.prompt_block(found) if found else None


def tutor_request(store: Store, session_id: str, transcript: str, tutor_name: str) -> TutorRequest:
    history = store.history(session_id)
    signals = rate_turn(transcript)
    left = store.minutes_left(session_id)
    note = coaching_note(
        [*store.learner_signals(session_id), signals], store.focus_patterns(), minutes_left=left
    )
    profile = store.get_profile()
    offer = store.pending_offer(session_id)
    if offer is not None:
        note = f"{note}\n{pending_note(offer)}"
    practising = False
    state = store.practice_state(session_id)
    if state is not None and state.ready and not state.done and (left is None or left > 0):
        note = practice.note(state)  # the practice replaces the usual steering
        practising = True
    return TutorRequest(
        history=conversation_for_tutor(history, transcript),
        learner_notes=store.learner_notes(),
        coaching=note,
        signals=signals,
        session_id=session_id,
        tutor_name=store.tutor_name(session_id, tutor_name),
        style=learner_profile.style_rules(profile.level, profile.strictness),
        max_corrections=learner_profile.max_corrections(profile.strictness),
        topic=store.session_topic(session_id),
        situation=situation_prompt(store, session_id),
        time_up=left is not None and left <= 0,
        offer=offer,
        practising=practising,
    )


def save_turn(
    store: Store,
    request: TutorRequest,
    turn: TutorTurn,
    *,
    transcript: str,
    audio_path: Path | None,
    idempotency_key: str | None = None,
    answer_ms: int | None = None,
) -> TurnResult:
    """Saves the whole exchange once the tutor has answered."""
    corrections = tidy_corrections(turn.corrections)[: request.max_corrections]
    # Time up is the server's call, not only the model's: the goodbye closes the session.
    end_session = turn.end_session or request.time_up
    try:
        tutor_turn_id = store.add_exchange(
            request.session_id,
            learner_text=transcript,
            audio_path=str(audio_path) if audio_path else None,
            corrections=corrections,
            tutor_reply=turn.reply,
            signals=request.signals,
            idempotency_key=idempotency_key,
            end_session=end_session,
            answer_ms=answer_ms,
        )
    except IntegrityError:
        # Two copies of the same request ran at once and the other saved first.
        if idempotency_key and (stored := stored_turn(store, request.session_id, idempotency_key)):
            return stored
        raise
    action, topic = resolve_action(store, request, turn)
    if request.practising:
        try:
            store.advance_practice(request.session_id, turn.practice_result)
        except Exception:  # a practice failure must never fail the turn
            log.exception("Could not move the practice on")
    try:
        said = store.tick_words(transcript, request.session_id)
    except Exception:  # a words failure must never fail the turn
        log.exception("Could not tick today's words")
        said = []
    return TurnResult(
        tutor_turn_id, transcript, turn.reply, corrections, end_session, action, topic, said
    )


def resolve_action(store: Store, request: TutorRequest, turn: TutorTurn) -> tuple[str, str | None]:
    """Turns what the tutor wrote into what the server allows. Starting or resuming needs the
    offer made in this session and the matching action; show hints pass through; everything
    else is `none`. The learner's words never reach this: only the tutor's fixed values do."""
    offer = request.offer
    if offer is not None:
        wanted = "resume_activity" if offer.kind == "resume" else "start_activity"
        if turn.action == wanted:
            accepted = store.accept_offer(request.session_id)
            if offer.type == "mistake_practice":
                store.begin_practice(request.session_id)
            return wanted, accepted
        if turn.offer_declined:
            store.decline_offer(request.session_id)
            return "none", None
    if turn.action in ("show_progress", "show_plan"):
        return turn.action, None
    if turn.action == "change_plan" and turn.plan_change is not None:
        if store.change_plan(turn.plan_change.op, turn.plan_change.value):
            return "change_plan", None
    return "none", None


async def prepare_practice(store: Store, tutor: Tutor, session_id: str) -> None:
    """Makes the practice sentences before the first practice turn. If Claude cannot, the
    practice is dropped and the talk goes on as usual. Spends its own tokens (counted)."""
    state = store.practice_state(session_id)
    if state is None or state.done or state.ready:
        return
    try:
        with metrics.usage_scope() as used:
            try:
                made = await tutor.practice_sentences(
                    state.pattern, state.total, store.learner_notes(), session_id=session_id
                )
            finally:
                store.add_claude_calls(session_id, used)
        clean = [" ".join(s.split())[: practice.SENTENCE_MAX_CHARS] for s in made if s.strip()]
        if len(clean) < state.total:
            raise ValueError("too few practice sentences")
        store.set_practice_sentences(session_id, clean)
    except Exception:
        log.warning("The practice sentences could not be made; the talk goes on without them")
        store.drop_practice(session_id)


async def take_turn(
    *,
    store: Store,
    tutor: Tutor,
    session_id: str,
    transcript: str,
    audio_path: Path | None,
    tutor_name: str,
    idempotency_key: str | None = None,
    answer_ms: int | None = None,
) -> TurnResult:
    """Asks the tutor first, and saves the exchange only once it has answered,
    so a failed turn can be retried without duplicating the learner's words."""
    await prepare_practice(store, tutor, session_id)
    request = tutor_request(store, session_id, transcript, tutor_name)
    turn = await tutor.respond(
        request.history,
        request.learner_notes,
        request.coaching,
        **request.kwargs(),
    )
    return save_turn(
        store,
        request,
        turn,
        transcript=transcript,
        audio_path=audio_path,
        idempotency_key=idempotency_key,
        answer_ms=answer_ms,
    )
