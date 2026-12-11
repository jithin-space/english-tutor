# Server

FastAPI backend for the English Tutor. One spoken turn at a time:
WAV upload → faster-whisper → Claude (reply + up to two corrections) → Kokoro voice.
See [ADR 0001](../docs/adr/0001-turn-based-http-before-pipecat.md) for why.

## Run it

```sh
cp .env.example .env          # set API_TOKEN (openssl rand -hex 32) and ANTHROPIC_API_KEY
docker compose up -d --build
curl http://127.0.0.1:8000/health
```

Data (database, recordings, Whisper models) lives in the `tutor-data` Docker volume.
The first turn is slow while the Whisper model downloads.
The server refuses to start with an empty or placeholder `API_TOKEN`.
For a VPS with HTTPS, backups and updates, follow [docs/deploy.md](../docs/deploy.md).
`scripts/smoke.sh` checks a running server end to end and times each step.

## API

All endpoints except `/health` need `Authorization: Bearer $API_TOKEN`.
Interactive docs are at `/docs` when `ENABLE_API_DOCS=true`.

| Endpoint | What it does |
|---|---|
| `POST /sessions` | Starts a session; returns `session_id` and a spoken greeting (personal once the tutor knows the learner) |
| `POST /sessions/{id}/turns` | Multipart: `audio` (WAV) or `text`. Returns `transcript`, `reply`, `corrections` (≤ 2) and `audio_base64` (MP3). Errors: 413 too long, 415 not WAV, 422 no speech, 502 tutor declined, 503 tutor or speech-to-text unavailable (safe to retry) |
| `POST /sessions/{id}/end` | Ends the session; returns the summary, strengths, error patterns, next focus and the learner's share of words spoken; updates the error log and the learner profile |

Try it without the app:

```sh
H="Authorization: Bearer $API_TOKEN"
SID=$(curl -s -X POST -H "$H" localhost:8000/sessions | jq -r .session_id)
curl -s -H "$H" -F audio=@turn.wav localhost:8000/sessions/$SID/turns | jq 'del(.audio_base64)'
curl -s -X POST -H "$H" localhost:8000/sessions/$SID/end | jq
```

## API cost and prompt caching

Every Claude call writes one log line with its token counts and time, but never the
learner's words:

```
claude_usage call=turn session=3f2a... model=claude-opus-5-5 input=212 cache_write=180 cache_read=1043 output=96 ms=1840
```

Turns are laid out so each one reads the cache the previous turn wrote: the system
prompt and learner notes come first and stay fixed for the session, the coaching note
for the turn comes last, and breakpoints sit on the system prompt and on the
learner's latest words (`app/tutor.py`, `ClaudeTutor.respond`). From the second or
third turn on, `cache_read` should cover most of the input. To check a session:

```bash
docker compose logs api | grep claude_usage
```

A prefix shorter than the model's minimum (512 tokens on the current Claude models)
is not cached, so the first turn of a session often shows `cache_write=0`. The
summary and greeting calls are one-offs and are not cached.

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
| `app/turns.py` | One learner turn: audio, transcription, tutor, saving |
| `app/tutor.py` | Claude prompts and structured replies |
| `app/coaching.py` | Turn rating and the per-turn coaching note |
| `app/stt.py`, `app/tts.py` | faster-whisper and Kokoro adapters |
| `app/db.py`, `app/store.py` | SQLAlchemy models and data access |
| `migrations/` | Alembic migrations (run on start-up; `alembic upgrade head` by hand) |
