import asyncio
import io
import wave
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app
from app.metrics import TokenUsage, report_usage
from app.replystream import ReplyEnd
from app.schemas import (
    Correction,
    ErrorPattern,
    FactUpdate,
    Message,
    PlanChange,
    SessionReview,
    ToneNote,
    TutorTurn,
)
from app.stt import UnreadableAudio
from app.tts import Spoken, WordTime
from app.tutor import TutorUnavailable

TOKEN = "test-token-0123456789-abcdefghijklmnop"


class FakeTranscriber:
    def __init__(self) -> None:
        self.text = "yesterday I go to office and meet my manager"
        self.fail = False
        self.unreadable = False

    async def transcribe(self, wav_path: Path) -> str:
        assert wav_path.exists()
        if self.unreadable:
            raise UnreadableAudio("cut off")
        if self.fail:
            raise RuntimeError("corrupt audio")
        return self.text


class FakeTutor:
    def __init__(self) -> None:
        self.calls: list[tuple[list[Message], str]] = []
        self.coaching: list[str] = []
        self.known_facts = ""
        self.greet_notes = ""
        self.focus: tuple[list[str], list[str]] = ([], [])
        self.tone_notes: list[ToneNote] = []
        self.profile_updates: list[FactUpdate] = [
            FactUpdate(
                action="add",
                key="client_call",
                category="upcoming_events",
                fact="Has a client call on Friday.",
            )
        ]
        self.error: Exception | None = None
        self.styles: list[tuple[str, int]] = []
        self.topics: list[str | None] = []
        self.situations: list[str | None] = []
        self.greets: list[tuple[str | None, bool]] = []
        self.greet_contexts: list[str | None] = []
        self.action = "none"  # what the fake tutor puts in its replies
        self.offer_declined = False
        self.plan_change: PlanChange | None = None
        self.names: list[str] = []  # tutor_name of each respond/greet call
        self.events: list[str] = []
        self.fail_after_reply = False
        self.goodbye = False  # the fake tutor sets end_session on its replies
        self.practice_results: list[str] = []  # what the fake tutor judges, one per turn
        self.practice_calls: list[tuple[str, int]] = []
        self.practice_fail = False

    async def respond(
        self,
        history: list[Message],
        learner_notes: str,
        coaching: str,
        *,
        session_id: str,
        tutor_name: str,
        style: str = "",
        max_corrections: int = 2,
        topic: str | None = None,
        situation: str | None = None,
    ) -> TutorTurn:
        self.topics.append(topic)
        self.situations.append(situation)
        self.styles.append((style, max_corrections))
        self.names.append(tutor_name)
        self.calls.append((history, learner_notes))
        self.coaching.append(coaching)
        if self.error:
            raise self.error
        report_usage(TokenUsage("fake-model", 120, 900, 0, 35))
        return TutorTurn(
            end_session=self.goodbye,
            action=self.action,  # type: ignore[arg-type]
            offer_declined=self.offer_declined,
            plan_change=self.plan_change,
            practice_result=self.practice_results.pop(0) if self.practice_results else "none",  # type: ignore[arg-type]
            reply="Nice! What did you talk about with your manager?",
            corrections=[
                Correction(
                    original="I go to office",
                    corrected="I went to the office",
                    explanation="Use the past tense for yesterday, and 'the office'.",
                    pattern="past_tense",
                ),
                Correction(original="a", corrected="b", explanation="c", pattern="articles"),
                Correction(original="x", corrected="y", explanation="z", pattern="word_choice"),
            ],
        )

    async def respond_stream(self, history, learner_notes, coaching, **kwargs):
        """The reply in small pieces, a ReplyEnd, then the turn. `events` records the order in
        which things happened, `fail_after_reply` makes the tutor fail once the reply is out."""
        turn = await self.respond(history, learner_notes, coaching, **kwargs)
        for i in range(0, len(turn.reply), 7):
            yield turn.reply[i : i + 7]
        yield ReplyEnd()
        await asyncio.sleep(0.05)  # corrections take a while: the first sentence can be spoken
        self.events.append("reply_written")
        if self.fail_after_reply:
            raise TutorUnavailable("Claude API error: APIConnectionError")
        self.events.append("turn_written")
        yield turn

    async def summarize(
        self, history: list[Message], known_facts: str, *, session_id: str
    ) -> SessionReview:
        self.known_facts = known_facts
        if self.error:
            raise self.error
        report_usage(TokenUsage("fake-model", 3000, 0, 0, 400, "summary"))
        return SessionReview(
            summary="Good session.",
            strengths=["Clear ideas"],
            errors=[
                ErrorPattern(
                    pattern="past_tense", example="I go to office", fix="I went to the office"
                )
            ],
            focus_next=["Past tense in stories"],
            profile_updates=self.profile_updates,
            focus_why=self.focus[0],
            focus_example=self.focus[1],
            tone_notes=self.tone_notes,
        )

    async def greet(
        self,
        learner_notes: str,
        *,
        session_id: str,
        tutor_name: str,
        topic: str | None = None,
        switched: bool = False,
        context: str | None = None,
    ) -> str:
        self.greets.append((topic, switched))
        self.greet_contexts.append(context)
        self.greet_notes = learner_notes
        self.names.append(tutor_name)
        if self.error:
            raise self.error
        report_usage(TokenUsage("fake-model", 500, 0, 0, 30, "greeting"))
        return "Welcome back! How did the client call go?"

    async def practice_sentences(
        self, pattern: str, count: int, learner_notes: str, *, session_id: str
    ) -> list[str]:
        self.practice_calls.append((pattern, count))
        if self.practice_fail:
            raise TutorUnavailable("Claude API error: APIConnectionError")
        report_usage(TokenUsage("fake-model", 200, 0, 0, 40, "practice"))
        return [f"Practice sentence {n + 1}." for n in range(count)]


class FakeSpeaker:
    audio_format = "mp3"

    def __init__(self) -> None:
        self.fail = False
        self.no_times = False
        self.spoken: list[str] = []
        self.log: list[str] | None = None  # shared with the tutor's events, to check order

    async def speak(self, text: str) -> bytes:
        self.spoken.append(text)
        if self.log is not None:
            self.log.append(f"spoke:{text}")
        if self.fail:
            raise RuntimeError("TTS down")
        return b"ID3fake-mp3"

    async def speak_timed(self, text: str) -> Spoken:
        """The same audio, with 100 ms per word unless `no_times` is set."""
        audio = await self.speak(text)
        if self.no_times:
            return Spoken(audio)
        return Spoken(
            audio, [WordTime(w, i * 100, i * 100 + 90) for i, w in enumerate(text.split())]
        )


@pytest.fixture(autouse=True)
def consent_off_unless_a_test_asks(monkeypatch):
    """REQUIRE_CONSENT is on by default; most tests are about something else, so they run with it
    off. The consent tests pass require_consent=True to their settings."""
    monkeypatch.setenv("REQUIRE_CONSENT", "false")


@pytest.fixture
def fakes():
    return FakeTranscriber(), FakeTutor(), FakeSpeaker()


@pytest.fixture
def client(tmp_path, fakes):
    transcriber, tutor, speaker = fakes
    settings = Settings(api_token=TOKEN, data_dir=tmp_path)
    app = create_app(settings, transcriber=transcriber, tutor=tutor, speaker=speaker)
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        yield c


@pytest.fixture
def client_keeping_audio(tmp_path, fakes):
    """Like `client`, but with KEEP_AUDIO_DAYS above 0, so recordings stay on disk."""
    transcriber, tutor, speaker = fakes
    settings = Settings(api_token=TOKEN, data_dir=tmp_path, keep_audio_days=3)
    app = create_app(settings, transcriber=transcriber, tutor=tutor, speaker=speaker)
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        yield c


def make_wav(seconds: float = 0.5) -> bytes:
    buffer = io.BytesIO()
    with wave.open(buffer, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(16000)
        w.writeframes(b"\x00\x00" * int(16000 * seconds))
    return buffer.getvalue()
