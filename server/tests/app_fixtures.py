"""The server's real answers, as the app sees them, for the app's own tests (layer A).

`build()` runs the real app with the test fakes through one journey and keeps each answer as
text. Ids, times and tokens are replaced by placeholders so a run is the same every time.
`scripts/app_fixtures.py` writes them to `tests/fixtures/app/`; `tests/test_app_fixtures.py`
fails when the server's answers drift away from the files, so the app never tests against a
shape the server no longer sends. Nothing here is learner data: the fakes make every word."""

import asyncio
import json
import re
import tempfile
import threading
import time
from datetime import UTC, datetime, timedelta
from pathlib import Path
from unittest.mock import patch

from fastapi.testclient import TestClient

from app import main as main_module
from app import store as store_module
from app.config import Settings
from app.main import create_app
from app.tutor import TutorUnavailable

from .conftest import FakeSpeaker, FakeTranscriber, FakeTutor

_ID = re.compile(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
_HEX = re.compile(r"\b[0-9a-f]{32}\b")
_STEP = re.compile(r'(?<="id": ")[0-9a-f]{8}(?=")')
_TIME = re.compile(r"\d{4}-\d\d-\d\d[T ]\d\d:\d\d:\d\d(\.\d+)?(Z|[+-]\d\d:\d\d)?")
_DATE = re.compile(r"\d{4}-\d\d-\d\d")
_TOKEN = re.compile(r"[A-Za-z0-9_-]{43}")
FIXED_NOW = datetime(2026, 1, 15, 10, 0, tzinfo=UTC)


class HeldTutor(FakeTutor):
    """The summary waits until `release` is set, so the pending answer is real. The hold closes
    the race with the background task: never replace it with a sleep."""

    def __init__(self) -> None:
        super().__init__()
        self.release = threading.Event()
        self.release.set()

    async def summarize(self, *args, **kwargs):  # type: ignore[no-untyped-def]
        await asyncio.to_thread(self.release.wait, 20)
        return await super().summarize(*args, **kwargs)


def scrub(text: str) -> str:
    for pattern, word in (
        (_ID, "<id>"),
        (_HEX, "<id>"),
        (_STEP, "<id>"),
        (_TIME, "<time>"),
        (_DATE, "<date>"),
        (_TOKEN, "<token>"),
    ):
        text = pattern.sub(word, text)
    return text


def pretty(body: object) -> str:
    return scrub(json.dumps(body, indent=2, sort_keys=True, ensure_ascii=False)) + "\n"


def _wait(client: TestClient, sid: str, want: str) -> dict:
    body: dict = {}
    for _ in range(100):
        body = client.get(f"/sessions/{sid}/summary").json()
        if body["status"] == want:
            return body
        time.sleep(0.05)
    raise RuntimeError(f"summary never became {want}: {body}")


def build() -> dict[str, str]:
    """All answers, with the clock frozen at FIXED_NOW. The words of the day, the streak and the
    time limits read the clock, so a real clock would change the files every day."""
    with (
        patch.object(store_module, "utcnow", lambda: FIXED_NOW),
        patch.object(main_module, "utcnow", lambda: FIXED_NOW),
    ):
        return _build()


def _build() -> dict[str, str]:
    out: dict[str, str] = {}
    fakes = (FakeTranscriber(), HeldTutor(), FakeSpeaker())
    with tempfile.TemporaryDirectory() as tmp:
        settings = Settings(
            api_token="fixture-owner-token-0123456789-abcdefghij",
            data_dir=Path(tmp),
            require_consent=True,
        )
        app = create_app(
            settings,
            transcriber=fakes[0],
            tutor=fakes[1],
            speaker=fakes[2],
            clock=lambda: FIXED_NOW,
        )
        with TestClient(app) as client:
            from app import auth

            store = app.state.store
            code = auth.new_invite_code()
            uid = store.create_user("Asha")
            store.create_invite(uid, auth.hash_invite_code(code), FIXED_NOW + timedelta(days=1))

            joined = client.post("/auth/redeem", json={"code": code, "device_name": "phone"})
            out["join.json"] = pretty(joined.json())
            client.headers["Authorization"] = f"Bearer {joined.json()['token']}"
            out["join_used_again.json"] = pretty(
                client.post("/auth/redeem", json={"code": code, "device_name": "phone"}).json()
            )

            refused = client.post("/sessions")
            out["consent_required.json"] = pretty({"status": refused.status_code, **refused.json()})
            client.post(
                "/me/consent", json={"version": settings.consent_version, "adult_confirmed": True}
            )
            out["profile.json"] = pretty(client.get("/me").json())
            out["keeps.json"] = pretty(client.get("/me/keeps").json())
            out["opening.json"] = pretty(client.get("/plan").json())

            started = client.post("/sessions", json={"minutes": 5})
            out["session_started.json"] = pretty(started.json())
            sid = started.json()["session_id"]
            streamed = client.post(f"/sessions/{sid}/turns/stream", data={"text": "I go to office"})
            out["turn_stream.ndjson"] = scrub(streamed.text)
            out["stats.json"] = pretty(client.get("/stats").json())

            fakes[1].release.clear()
            client.post(f"/sessions/{sid}/end?background=true")
            out["summary_pending.json"] = pretty(client.get(f"/sessions/{sid}/summary").json())
            fakes[1].release.set()
            out["summary_ready.json"] = pretty(_wait(client, sid, "ready"))
            out["opening_with_step.json"] = pretty(client.get("/plan").json())

            failed_id = client.post("/sessions").json()["session_id"]
            client.post(f"/sessions/{failed_id}/turns", data={"text": "I go to office"})
            fakes[1].error = TutorUnavailable("Claude API error: APIConnectionError")
            client.post(f"/sessions/{failed_id}/end?background=true")
            out["summary_failed.json"] = pretty(_wait(client, failed_id, "failed"))
            open_id = client.post("/sessions").json()["session_id"]
            fakes[1].error = TutorUnavailable("Claude API error: APIConnectionError")
            down = client.post(f"/sessions/{open_id}/turns", data={"text": "hello"})
            out["error_503.json"] = pretty({"status": down.status_code, **down.json()})
            fakes[1].error = None

            long_id = client.post("/sessions", json={"minutes": 5}).json()["session_id"]
            client.post(f"/sessions/{long_id}/turns", data={"text": "hello"})
            later = FIXED_NOW + timedelta(minutes=16)
            with patch.object(store_module, "utcnow", lambda: later):
                too_long = client.post(f"/sessions/{long_id}/turns", data={"text": "forgot"})
            out["error_409_session_too_long.json"] = pretty(
                {"status": too_long.status_code, **too_long.json()}
            )

            client.headers["Authorization"] = "Bearer not-a-real-token"
            unauth = client.get("/me")
            out["error_401.json"] = pretty({"status": unauth.status_code, **unauth.json()})
    return out
