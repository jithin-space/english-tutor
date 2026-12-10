# Server

FastAPI backend for the English Tutor. One spoken turn at a time:
WAV upload → faster-whisper → Claude (reply + up to two corrections) → Kokoro voice.
See [ADR 0001](../docs/adr/0001-turn-based-http-before-pipecat.md) for why.

## Run it

```sh
cp .env.example .env          # fill in API_TOKEN and ANTHROPIC_API_KEY
docker compose up -d --build
curl http://127.0.0.1:8000/health
```

The first turn is slow while the Whisper model downloads into `data/models/`.
On a VPS, put a reverse proxy with HTTPS in front of port 8000.

## API

All endpoints except `/health` need `Authorization: Bearer $API_TOKEN`.
Interactive docs are at `/docs`.

| Endpoint | What it does |
|---|---|
| `POST /sessions` | Starts a session; returns `session_id` and a spoken greeting |
| `POST /sessions/{id}/turns` | Multipart: `audio` (WAV) or `text`. Returns `transcript`, `reply`, `corrections` (≤ 2) and `audio_base64` (MP3) |
| `POST /sessions/{id}/end` | Ends the session; returns the summary, strengths, error patterns and next focus, and updates the error log |

Try it without the app:

```sh
H="Authorization: Bearer $API_TOKEN"
SID=$(curl -s -X POST -H "$H" localhost:8000/sessions | jq -r .session_id)
curl -s -H "$H" -F audio=@turn.wav localhost:8000/sessions/$SID/turns | jq 'del(.audio_base64)'
curl -s -X POST -H "$H" localhost:8000/sessions/$SID/end | jq
```

## Develop

```sh
python -m venv .venv && . .venv/bin/activate
pip install -e ".[dev]"            # add ",stt" to run real speech-to-text locally
ruff check . && ruff format --check . && mypy app && pytest
```

Tests use fake speech-to-text, tutor and voice, so they never call paid APIs.

## Layout

| Path | Purpose |
|---|---|
| `app/main.py` | HTTP routes and wiring |
| `app/tutor.py` | Claude prompts and structured replies |
| `app/stt.py`, `app/tts.py` | faster-whisper and Kokoro adapters |
| `app/db.py`, `app/store.py` | SQLAlchemy models and data access |
| `migrations/` | Alembic migrations (run on start-up; `alembic upgrade head` by hand) |
