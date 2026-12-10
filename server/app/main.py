"""HTTP API for the English Tutor: one spoken turn at a time."""

import base64
import hmac
import logging
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import Depends, FastAPI, Form, HTTPException, Request, UploadFile, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

from .config import Settings, get_settings
from .schemas import Message, SessionEndOut, SessionOut, TurnOut
from .store import Store
from .stt import FasterWhisperTranscriber, Transcriber
from .tts import KokoroSpeaker, Speaker
from .tutor import ClaudeTutor, Tutor, TutorRefused

log = logging.getLogger("english_tutor")

MAX_AUDIO_BYTES = 20 * 1024 * 1024  # about 10 minutes of 16 kHz mono WAV
GREETING = "Hi! It's good to hear from you. What's been happening in your day so far?"


def create_app(
    settings: Settings | None = None,
    *,
    transcriber: Transcriber | None = None,
    tutor: Tutor | None = None,
    speaker: Speaker | None = None,
) -> FastAPI:
    settings = settings or get_settings()

    @asynccontextmanager
    async def lifespan(app: FastAPI) -> AsyncIterator[None]:
        app.state.settings = settings
        app.state.store = Store.for_data_dir(settings.data_dir)
        app.state.transcriber = transcriber or FasterWhisperTranscriber(
            settings.whisper_model, settings.whisper_device, settings.whisper_compute_type
        )
        app.state.tutor = tutor or ClaudeTutor(
            settings.claude_model,
            turn_effort=settings.claude_turn_effort,
            summary_effort=settings.claude_summary_effort,
            fallbacks=settings.claude_fallbacks,
        )
        app.state.speaker = speaker or KokoroSpeaker(
            settings.tts_url, settings.tts_voice, settings.tts_speed
        )
        yield
        if hasattr(app.state.speaker, "aclose"):
            await app.state.speaker.aclose()

    app = FastAPI(title="English Tutor", version="0.1.0", lifespan=lifespan)
    bearer = HTTPBearer(auto_error=False)

    def require_token(
        request: Request, creds: HTTPAuthorizationCredentials | None = Depends(bearer)
    ) -> None:
        expected = request.app.state.settings.api_token
        if creds is None or not hmac.compare_digest(creds.credentials, expected):
            raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Invalid or missing token")

    def open_session(request: Request, session_id: str) -> str:
        state = request.app.state.store.session_state(session_id)
        if state is None:
            raise HTTPException(status.HTTP_404_NOT_FOUND, "Session not found")
        if state == "ended":
            raise HTTPException(status.HTTP_409_CONFLICT, "Session has ended")
        return session_id

    async def speak(request: Request, text: str) -> tuple[str | None, str | None]:
        """Returns (format, base64 audio), or (None, None) if TTS is unavailable."""
        speaker: Speaker = request.app.state.speaker
        try:
            audio = await speaker.speak(text)
        except Exception:  # the text reply is still useful without audio
            log.exception("Text-to-speech failed")
            return None, None
        return speaker.audio_format, base64.b64encode(audio).decode()

    @app.get("/health")
    async def health() -> dict[str, str]:
        return {"status": "ok"}

    @app.post("/sessions", dependencies=[Depends(require_token)], response_model=SessionOut)
    async def start_session(request: Request) -> SessionOut:
        store: Store = request.app.state.store
        session_id = store.create_session()
        store.add_turn(session_id, "tutor", GREETING)
        audio_format, audio_b64 = await speak(request, GREETING)
        return SessionOut(
            session_id=session_id,
            greeting=GREETING,
            audio_format=audio_format,
            audio_base64=audio_b64,
        )

    @app.post(
        "/sessions/{session_id}/turns",
        dependencies=[Depends(require_token)],
        response_model=TurnOut,
    )
    async def take_turn(
        request: Request,
        session_id: str = Depends(open_session),
        audio: UploadFile | None = None,
        text: str | None = Form(default=None),
    ) -> TurnOut:
        """Send one spoken turn as a WAV file (field "audio"), or typed text (field "text")."""
        store: Store = request.app.state.store
        audio_path: Path | None = None

        if audio is not None:
            data = await audio.read(MAX_AUDIO_BYTES + 1)
            if len(data) > MAX_AUDIO_BYTES:
                raise HTTPException(status.HTTP_413_CONTENT_TOO_LARGE, "Recording is too long")
            if data[:4] != b"RIFF" or data[8:12] != b"WAVE":
                raise HTTPException(status.HTTP_415_UNSUPPORTED_MEDIA_TYPE, "Send a WAV file")
            audio_dir = request.app.state.settings.data_dir / "audio" / session_id
            audio_dir.mkdir(parents=True, exist_ok=True)
            audio_path = audio_dir / f"{len(store.history(session_id)):04d}.wav"
            audio_path.write_bytes(data)
            transcript = await request.app.state.transcriber.transcribe(audio_path)
        elif text and text.strip():
            transcript = text.strip()
        else:
            raise HTTPException(status.HTTP_422_UNPROCESSABLE_CONTENT, "Send audio or text")

        if not transcript:
            raise HTTPException(
                status.HTTP_422_UNPROCESSABLE_CONTENT, "I couldn't hear any speech. Try again?"
            )

        learner_turn_id = store.add_turn(
            session_id, "learner", transcript, str(audio_path) if audio_path else None
        )
        history = store.history(session_id)
        # Claude expects the conversation to start with the learner, so the
        # greeting is folded into the first learner message's context.
        if history and history[0].role == "tutor":
            history = [
                Message(role="learner", text=f'(You opened with: "{history[0].text}")'),
                *history,
            ]
        try:
            turn = await request.app.state.tutor.respond(history, store.learner_notes())
        except TutorRefused as exc:
            log.warning("%s", exc)
            raise HTTPException(status.HTTP_502_BAD_GATEWAY, "The tutor could not answer") from exc

        corrections = turn.corrections[:2]
        store.add_corrections(learner_turn_id, corrections)
        tutor_turn_id = store.add_turn(session_id, "tutor", turn.reply)
        audio_format, audio_b64 = await speak(request, turn.reply)
        return TurnOut(
            turn_id=tutor_turn_id,
            transcript=transcript,
            reply=turn.reply,
            corrections=corrections,
            audio_format=audio_format,
            audio_base64=audio_b64,
        )

    @app.post(
        "/sessions/{session_id}/end",
        dependencies=[Depends(require_token)],
        response_model=SessionEndOut,
    )
    async def end_session(
        request: Request, session_id: str = Depends(open_session)
    ) -> SessionEndOut:
        store: Store = request.app.state.store
        try:
            summary = await request.app.state.tutor.summarize(store.history(session_id))
        except TutorRefused as exc:
            raise HTTPException(status.HTTP_502_BAD_GATEWAY, "Could not summarise") from exc
        store.end_session(session_id, summary)
        return SessionEndOut(session_id=session_id, **summary.model_dump())

    return app


def app_factory() -> FastAPI:
    """Entry point for uvicorn: `uvicorn app.main:app_factory --factory`."""
    logging.basicConfig(level=logging.INFO)
    return create_app()
