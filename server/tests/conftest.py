import io
import wave
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app
from app.metrics import TokenUsage, report_usage
from app.schemas import Correction, ErrorPattern, FactUpdate, Message, SessionReview, TutorTurn
from app.stt import UnreadableAudio

TOKEN = "test-token-0123456789"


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
        self.greets: list[tuple[str | None, bool]] = []
        self.names: list[str] = []  # tutor_name of each respond/greet call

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
    ) -> TutorTurn:
        self.topics.append(topic)
        self.styles.append((style, max_corrections))
        self.names.append(tutor_name)
        self.calls.append((history, learner_notes))
        self.coaching.append(coaching)
        if self.error:
            raise self.error
        report_usage(TokenUsage("fake-model", 120, 900, 0, 35))
        return TutorTurn(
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
        )

    async def greet(
        self,
        learner_notes: str,
        *,
        session_id: str,
        tutor_name: str,
        topic: str | None = None,
        switched: bool = False,
    ) -> str:
        self.greets.append((topic, switched))
        self.greet_notes = learner_notes
        self.names.append(tutor_name)
        if self.error:
            raise self.error
        report_usage(TokenUsage("fake-model", 500, 0, 0, 30, "greeting"))
        return "Welcome back! How did the client call go?"


class FakeSpeaker:
    audio_format = "mp3"

    def __init__(self) -> None:
        self.fail = False

    async def speak(self, text: str) -> bytes:
        if self.fail:
            raise RuntimeError("TTS down")
        return b"ID3fake-mp3"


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
