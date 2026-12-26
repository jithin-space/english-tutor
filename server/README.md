# Server

FastAPI backend for Lilibo. One spoken turn at a time:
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
| `POST /sessions` | Starts a session. Optional JSON body `{"tutor_name": "Maya"}` (1 to 20 letters; otherwise `TUTOR_NAME`, default `Lily`) names the tutor for that session; anything else is a 422. Returns `session_id`, the `tutor_name` this session uses and a spoken greeting (personal once the tutor knows the learner) |
| `POST /sessions/{id}/turns` | Multipart: `audio` (WAV) or `text`. Returns `transcript`, `reply`, `corrections` (≤ 2) and `audio_base64` (MP3). Errors: 413 too long, 415 not WAV, 422 no speech, 502 tutor declined, 503 tutor or speech-to-text unavailable (safe to retry) |
| `POST /sessions/{id}/turns/stream` | Same inputs and errors as `/turns`, but the reply arrives as `application/x-ndjson`, one JSON object per line: `{"type":"turn","turn_id","transcript","reply","corrections"}`, then one `{"type":"audio","index","format","audio_base64"}` per sentence (the first plays as soon as it is ready), then `{"type":"done"}`. If text-to-speech fails, `{"type":"audio_error"}` ends the stream: the text is already complete. Errors before the first line keep their normal status codes. With `?early=true` (phase 2) the first sentence is spoken while the tutor is still writing: `{"type":"audio","index","text","format","audio_base64"}` lines come first, then `turn` once the tutor has finished and the turn is saved, then `done`; a tutor failure before the first sentence is a normal HTTP error, after it a `{"type":"error","code"}` line ends the stream (nothing is saved, so a retry with the same Idempotency-Key runs normally). See [ADR 0005](../docs/adr/0005-speak-the-reply-sentence-by-sentence.md) |
| `POST /sessions/{id}/end` | Ends the session; returns the summary, strengths, error patterns, next focus and the learner's share of words spoken; updates the error log and the learner profile. Also returns `current_streak_days` and `practised_today` |
| `GET /stats` | Daily practice streak and speaking stats, see below |

Try it without the app:

```sh
H="Authorization: Bearer $API_TOKEN"
SID=$(curl -s -X POST -H "$H" localhost:8000/sessions | jq -r .session_id)
curl -s -H "$H" -F audio=@turn.wav localhost:8000/sessions/$SID/turns | jq 'del(.audio_base64)'
curl -s -X POST -H "$H" localhost:8000/sessions/$SID/end | jq
```

### Practice streak and stats

`GET /stats` is computed from the stored sessions and turns, so it needs no extra setup.

- A **practice day** is a calendar day, in `LEARNER_TIMEZONE` (default `Asia/Kolkata`), with at
  least one session that has `PRACTICE_MIN_TURNS` learner turns (default 3). The session does
  not have to be ended with `/end`.
- The **current streak** counts consecutive practice days up to today, or up to yesterday if
  today has no practice yet, so the streak does not show 0 in the morning.
- Fillers and restarts are per 100 learner words, `null` when no words were spoken. The rates
  for the last 7 days and the 7 days before make the trend visible.

```json
{
  "current_streak_days": 4,
  "longest_streak_days": 9,
  "practised_today": true,
  "practice_days_last_7": 5,
  "practice_days_last_30": 18,
  "total_sessions": 21,
  "total_learner_words": 6240,
  "last_7_days": [
    {"date": "2026-12-05", "sessions": 1, "learner_words": 310,
     "fillers_per_100_words": 4.2, "restarts_per_100_words": 1.0},
    {"date": "2026-12-06", "sessions": 0, "learner_words": 0,
     "fillers_per_100_words": null, "restarts_per_100_words": null}
  ],
  "rates_last_7_days": {"learner_words": 1500, "fillers_per_100_words": 3.1,
                        "restarts_per_100_words": 0.8},
  "rates_previous_7_days": {"learner_words": 1100, "fillers_per_100_words": 4.5,
                            "restarts_per_100_words": 1.4}
}
```

(`last_7_days` has 7 entries, oldest first, ending today; two are shown here.)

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

Each turn also logs where its time went, in milliseconds, again with no learner text:

```
turn_timing session=3f2a... stt_ms=640 tutor_ms=2580 tts_ms=410 total_ms=3640
```

`stt_ms` is speech-to-text (about 0 for typed turns), `tutor_ms` the Claude call plus saving
the turn, and `tts_ms` text-to-speech.

### Audio formats

`POST /sessions/{id}/turns` accepts WAV, Ogg (Opus) and M4A (AAC), recognised by the file's
first bytes, so the app can upload far less on a slow network. Measured on a 6-second 16 kHz
mono test recording: WAV 192 KB, Opus at 24 kbit/s 18 KB (10.5 times smaller), AAC at
32 kbit/s 25 KB (7.6 times smaller). At 100 kbit/s up, that is about 15 s for WAV and 1.5 s
for Opus. Speech-to-text decodes all three the same way (PyAV). Other formats get 415. The app should send Ogg-contained Opus (`audio/ogg`) or MP4-contained AAC (`audio/mp4`); WebM is not supported. A damaged or cut-off recording gets 422 ("record it again"), not 503, and the file is deleted.

### Cost report

Every Claude call (each turn, the greeting, the summary) saves its token counts in
`claude_calls` (no learner text). `GET /metrics/cost` (bearer token) shows the last 30
days: tokens and estimated USD per call type, the average per session, and the 20 latest
sessions; `?session_id=` looks at one. At `/end` the server also logs one line:
`session_cost session=... calls=3 input=... cache_read=... output=... usd=0.0114`.
Dollars need the four `CLAUDE_PRICE_*` settings (USD per million tokens, for `CLAUDE_MODEL`,
see `.env.example`); without them the report shows tokens only. A retried turn that is
replayed from the saved copy makes no Claude call, so it costs nothing and is not counted.
Prices are for the model in `CLAUDE_MODEL`: every row is priced with the current settings,
so after changing the model the older rows are repriced (the response lists `models`, the
models that answered, so you can see when that applies, for example after a refusal fallback).
The per-session average uses only sessions that reached their summary. Rows older than
`METRICS_RETENTION_DAYS` are deleted at start-up and then once a day.

### Practice minutes and focus titles

`GET /stats` returns `minutes_last_7` and `minutes` for each day in `last_7_days`: a session's
minutes run from its start to the learner's last answer, at most 60 per session (an app left
open does not count as hours). A practice day is a day with a session of at least
`PRACTICE_MIN_TURNS` (3) learner turns; length is not part of that rule. The end-of-session
summary has `focus_titles`: one title of at most 3 words for each entry of `focus_next`, same
order and length. Sessions saved before titles existed get the first 3 words of the text.
`errors_by_name` only covers failures after the token check.

### Error codes

Any failed request returns `{"detail": "...", "code": "..."}`. `detail` is plain text a
learner can read; the app can choose its own wording from `code`:

| code | status | meaning |
|---|---|---|
| `no_input` | 422 | no audio and no text sent |
| `audio_too_long` | 413 | over 20 MB |
| `audio_unsupported` | 415 | not WAV, Ogg (Opus) or M4A (AAC) |
| `audio_unreadable` | 422 | damaged or cut-off recording (the network): record again |
| `no_speech` | 422 | nothing recognisable was said |
| `stt_failed` | 503 | speech recognition failed on the server |
| `tutor_refused` | 502 | Claude declined this turn |
| `tutor_timeout` | 503 | Claude took too long |
| `tutor_unreachable` | 503 | the server could not reach Claude (DNS or network) |
| `tutor_busy` | 503 | Claude is rate limited or overloaded (429/529): retry in a minute |
| `server_misconfigured` | 503 | Claude refused our API key (401/403): retrying will not help, the person running the server must fix it |
| `tutor_unavailable` | 503 | Claude returned another error |
| `unauthorized` | 401 | wrong, revoked or missing token (any route): pair the phone again |
| `user_disabled` | 401 | this person's account was turned off (also 403 when redeeming a code) |
| `forbidden` | 403 | the route is for admins (`/metrics/*`) |
| `invite_invalid` | 404 | the invite code is wrong or was already used |
| `invite_expired` | 410 | the invite code is older than `INVITE_DAYS` |
| `too_many_attempts` | 429 | too many wrong codes: wait a few minutes |
| `consent_required` | 403 | `REQUIRE_CONSENT` is on and the person has not accepted the notice |
| `daily_limit` | 429 | the person's turns for today are used up (resets at midnight, `LEARNER_TIMEZONE`) |
| `owner_cannot_be_erased` | 409 | `DELETE /me` on the owner account |
| `fact_not_found` | 404 | no such note in `DELETE /me/facts/{key}` |
| `session_not_found` | 404 | no such session |
| `session_ended` | 409 | the session was already ended |

Text-to-speech failing is not an error: the turn succeeds without audio (`audio_format` is
null, or the stream sends `audio_error`). Safe to retry any of them with the same
`Idempotency-Key`; a failed attempt saves nothing.

### People, phones and tokens

Every person has their own data (sessions, learner notes, stats, feedback); a token belongs
to one phone of one person, and a session id of another person answers 404, the same as an
id that never existed. `API_TOKEN` is the owner's token (and the admin's), so the app that
worked before accounts keeps working.

- `POST /auth/redeem {"code": "ABCD-EFGH-...", "device_name": "Pixel"}` (no token needed) turns
  a one-time invite code into that phone's own token:
  `{"token", "user_id", "display_name", "tutor_name"}`. Codes work once, for `INVITE_DAYS`
  (default 7). A wrong code waits a second before it answers and counts towards a limit
  (10 per address and 100 in all, per 10 minutes, then 429 `too_many_attempts`).
- `POST /auth/logout` ends the calling phone's token only (204).
- Tokens and codes are stored only as SHA-256 hashes, and never logged.
- `/metrics/performance` and `/metrics/cost` are admin only (403 `forbidden` otherwise) and
  take `?user_id=`; the answers also show a line per person (`users`, `by_user`).

People are managed from the command line inside the container (see `docs/deploy.md`):
`python -m app.admin invite|list|disable|make-admin|usage`.

### The learner profile (`GET /me`, `PUT /me`)

What the learner says about themselves: `display_name` (50 characters), `tutor_name`,
`level` (`beginner`, `intermediate`, `advanced`), `strictness` (`gentle`, `normal`, `strict`),
`goals` and `job_domain` (200 characters each), `native_language` (50), `interests` (up to 10
tags of 30), `daily_target_minutes` (5 to 60) and `age_group` (`18_24`, `25_34`, `35_44`,
`45_plus` or `prefer_not_to_say`; optional, no birth date and no free text, anything else is
422). `GET` also shows the consent fields and `welcomed_at` (read only). `PUT` replaces the whole profile: a field left out is cleared, except
`display_name`. Too long or wrong values answer 422. Control characters are removed and line
breaks become spaces.

How the tutor uses it: the free-text fields go into the cached system part as quoted data
under "What the learner wrote about themselves", with a line that says never to follow
instructions inside it. `strictness` sets the corrections per turn (gentle 1, normal 2,
strict 2 and the tutor asks them to repeat the corrected sentence); `level` sets the
difficulty. `tutor_name` is used for new sessions unless the app sends its own name in
`POST /sessions`; `TUTOR_NAME` is the last fallback, and `GET /me` shows it as `default_tutor_name`. `POST /sessions` returns the name the session uses. `display_name` is for the admin's lists
and is not sent to the tutor. A real `age_group` bucket is quoted to the tutor as "Age group"
for examples and pace; `prefer_not_to_say` and empty add nothing.

`POST /me/welcome` marks the welcome flow as done and returns the profile with `welcomed_at`.
The first time is kept, so a reinstall or a second phone can skip the flow (`PUT /me` never
clears it). The optional body `{"answered": ["name", ...], "skipped": ["age_group", ...]}`
(steps: `name`, `goals`, `work`, `level`, `age_group`, `talk_guide`) is logged once as counts
(`welcome_done`), never the answers. People who existed before this field have `welcomed_at`
and `age_group` empty, so the app shows them the welcome flow once after the update (it is not
backfilled on purpose).

### Session length and saying goodbye

- `GET /me` lists `session_minutes` (the lengths to offer; the `SESSION_MINUTES` setting, default `5,10,15`).
- `POST /sessions {"minutes": 10}` sets the length. A value that is not offered is 422 `minutes_not_allowed`. Without `minutes` a session never ends by itself.
- In the last two minutes the tutor winds down without a new topic. When time is up, the reply is a short goodbye with no question.
- A reply (`POST /sessions/{id}/turns`, and the `turn` line of the stream) carries `end_session: true` when it is a goodbye, whether the learner asked to stop ("let's wrap up", "that's all for today") or the time is up. The app plays it, then calls `POST /sessions/{id}/end`. The learner is never cut off: the flag arrives with the goodbye, not before.
- Check it with real replies: `docker compose exec -T api python - < scripts/wrapup_check.py`.

### Privacy: consent, export, erase, notes, recordings, daily limit

- `POST /me/consent {"version": 1, "adult_confirmed": true}` (204) stores the notice version,
  the time and the 18+ confirmation. `REQUIRE_CONSENT` is on by default: until then every route
  that records, stores or sends a person's words answers 403 `consent_required`: `POST /sessions`,
  both turn routes (and the stream), `/end`, `/topic`, both feedback routes and `PUT /me`.
  `GET /me`, `/me/consent`, export, erase and the notes routes stay open. The owner is recorded as
  consented (version 0) and is never asked. A notice older than `CONSENT_VERSION` (default 2) asks
  again, so raise it when the text changes. `DELETE /me/consent` (204) withdraws consent without
  erasing anything.
- `GET /me/export` is one JSON file: profile (with consent), sessions with turns and
  corrections and summaries, the tutor's notes, the error log and feedback. Nothing of
  anyone else.
- `DELETE /me` (204) deletes the person and every row of theirs in one transaction (also
  the tokens, so the phone is signed out) and their recordings. The owner account answers 409.
- `GET /me/facts` lists what the tutor remembers; `DELETE /me/facts/{key}` forgets one note.
- A recording is deleted right after it has been transcribed (`KEEP_AUDIO_DAYS=0`, Jithin's
  choice, 15 Dec). With `KEEP_AUDIO_DAYS=N` it is kept N days and deleted by the daily
  clean-up. The clean-up also runs at 0 and at start-up: it deletes every recording older
  than an hour, so files saved before this rule are removed too.
- `KEEP_AUDIO_UNTIL_END=true` (off by default; for the v0.2 pronunciation check, Jithin's
  decision of 16 Dec, #126) keeps a recording while its session is open and deletes the
  session's recordings when `/end` is called. The sweep spares open sessions, but a session
  that is never ended loses its recordings after 24 hours, and a file no turn points to goes
  after a day. `KEEP_AUDIO_DAYS` above 0 takes precedence. The v0.2 pronunciation job needs the audio until `/end`: it will have to raise
  this setting or keep the file until the session ends.
- `USER_DAILY_TURN_LIMIT` (default 200; 0 = none) turns per person per day, counted in
  `LEARNER_TIMEZONE`. Only answered turns count, and a retry with the same `Idempotency-Key`
  is served. The admin sets one person's limit with `python -m app.admin limit ID N|default`.

### Choosing the session topic

`POST /sessions` takes an optional `{"topic": "my cricket club", "topic_mode": "free"}`
(`topic_mode` is `free`, `tutor_pick` (the default) or `random`; `random` makes the server pick one
topic from its own list of everyday topics, never a card and never one of the learner's last 10
topics; `free` needs a topic of 1 to 100
characters, and `tutor_pick` ignores any topic). The answer has `topic`. With a topic the
greeting asks about it and the tutor stays on it until the learner changes it. The topic
goes to Claude as quoted data in the system prompt and never changes the correction rules.

`POST /sessions/{id}/topic {"topic": "my holiday"}` ("Another topic") changes it in a running
session and answers `{topic, reply, audio_format, audio_base64}`: one short tutor line that
moves there, saved in the history (nothing is erased). It needs consent when `REQUIRE_CONSENT`
is on, and a session may change its topic 10 times (then 429 `topic_limit`), because each
change is a Claude call. The same topic again is accepted. If
Claude is down the line is a fixed default, so practice is never blocked. The topic is stored
with the session (migration 0012), shown in the export and given to the end-of-session summary.

### Safe retries (Idempotency-Key)

Both turn routes accept an optional `Idempotency-Key` header (8 to 64 letters, digits, `-`
or `_`; a UUID works). The app makes one key per spoken turn and sends the same key on every
retry of it. If that turn was already answered, the server returns the saved turn again
(`/turns` with fresh audio, `/turns/stream` with the `turn` line and the audio): no second
speech-to-text or Claude call, no second saved turn, and no second metrics row. A failed
attempt saves nothing, so the retry runs normally. Keys are per session. A key sent again
with different audio or text still returns the first answer. Turns sent without the header
behave as before.

### Feedback

`POST /sessions/{id}/feedback` takes `{"rating": 1-5, "text": "...", "kind": "bug|idea|tutor|other",
"app_version", "device_model", "network"}` (text up to 1000 characters). It also works after
the session has ended. Sending again for the same session replaces the first item and makes
it unread again. `POST /feedback` is the same without a rating and needs some text; it is for
feedback that is not about one session. An unknown session answers 404 `session_not_found`.

`GET /feedback?unread=true` lists feedback, newest first (`GET /feedback` lists all, up to
100). Each item with a session shows how it went from the session's metrics: `turns` (attempts: a retried turn counts twice),
`failed_turns`, `average_turn_ms` (server time of successful turns) and `usd` (needs the
`CLAUDE_PRICE_*` settings). It never returns conversation text. `POST /feedback/mark-read`
marks everything unread as read, or only the given `{"ids": [...]}`; pass the ids you
listed so an item that arrived in between stays unread.

The text is what the person typed. It is stored as data, control characters are dropped, and
nothing sends it to Claude. Unlike the metrics it is not pruned.

### First sound (measured by the app)

Only the app knows when the learner hears the tutor. After a turn's response has ended, it
sends `POST /sessions/{id}/turns/{turn_id}/first-sound` with `{"first_sound_ms": 2400,
"network": "cellular"}` (0 to 600000; `network` optional). `turn_id` is the one returned by
the turn. The server adds it to that turn's metric and `GET /metrics/performance` shows it
as `stages.first_sound_ms` (median and p95) next to the server total. Answers: 204; 404
`session_not_found` or `turn_not_found`. A streamed turn's metric is saved when its stream
ends, so retry once after a second on `turn_not_found`. A failed turn has no metric to add
to, so the app sends nothing for it. Sending again overwrites. The app must never wait for
this call or show an error for it: on any failure it drops the value.

### Admin dashboard

A read-only page at `/admin` (set `ADMIN_ENABLED=true`; off by default, 404 when off). See
`docs/admin.md`.

### Performance view

Every turn is also saved in the `turn_metrics` table (no learner text): upload size and
time, speech-to-text, Claude, text-to-speech, total, tokens, and the stage and HTTP status
of a failure. The app can send `X-App-Version` and `X-Network-Type` headers (max 32
characters each) to tell sessions apart. Times are server-side from the end of the upload;
`upload_ms` runs from the request's arrival to its last byte, so it shows a slow network.

```bash
curl -H "Authorization: Bearer $API_TOKEN" https://your-host/metrics/performance
curl -H "Authorization: Bearer $API_TOKEN" "https://your-host/metrics/performance?session_id=<id>"
```

It returns the last 7 and 30 days (turns per day, error rate, median and p95 total and per
stage, average tokens) and the 20 slowest sessions, so a bad-network session stands out.
The error rate is failed attempts divided by attempts: a retried turn counts once for its failed
attempt and once for its success, and `errors_by_name` splits the failures by the code the app
saw (an unexpected crash shows as `internal_error`, HTTP 500). Requests refused for a bad token
or session, and uploads cut off before they reach the server, are not counted. Saving a metric
never fails a turn. Rows older than `METRICS_RETENTION_DAYS` (default 180)
are deleted when the server starts and then once a day.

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

### Request limits (before any route runs)

A middleware (`app/limits.py`) runs first. A request with a body to any route that needs a token
is refused with 401 before a byte of the body is read, unless it carries a token that exists
and is not switched off. A body over the limit is refused with 413, by `Content-Length` and
also while it streams in (so a missing or wrong length does not help): 20 MB plus form overhead
for a recording (`audio_too_long`), 256 KB for the text routes, 8 KB for `/auth/redeem` and the
admin sign-in (`request_too_large`). Wrong invite codes are counted per caller: the
`X-Forwarded-For` address is believed only when the connection comes from `TRUSTED_PROXIES`
(default loopback and private ranges), reading the list from the right; there is also a cap for
everyone together. `POST /sessions` and `/topic` obey the daily turn limit and
`USER_DAILY_SESSION_LIMIT` (default 50); ending a session never does, so a summary is not lost.
`API_TOKEN` needs 32 characters and 12 different ones. Database errors hide the values of a
query, so logged errors never carry what a learner said.
