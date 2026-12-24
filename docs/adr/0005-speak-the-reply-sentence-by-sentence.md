# 0005. Speak the reply sentence by sentence

- Status: accepted (phase 1 built on the server and in the app; phase 2 built on the server, opt-in with `?early=true`, and in the app behind the Settings switch "Faster replies (experimental)", off by default)
- Date: 2026-12-11

## Context

Issue #28 asks for faster turns. Jithin's goal, "about 2 seconds", is read as
**time to first sound**: the time from releasing the talk button to the first
spoken word of the tutor. Measured on his laptop (CPU only, `claude-sonnet-5-5`,
effort low, Whisper `small.en`, Kokoro), the server alone takes 5.6 to 9 s per turn:

| Stage | Time |
|---|---:|
| Speech-to-text | 1.6 to 3.9 s (the first call includes warm-up) |
| Claude (reply and corrections) | 2.2 to 4.7 s |
| Text-to-speech of the whole reply | 3.0 to 4.1 s |

The reply is 26 to 30 words. Today the server waits for Claude to finish, speaks the
whole reply in one Kokoro call, and returns one JSON body with the text, the
corrections and the whole MP3 in base64. The app plays nothing until all of that has
arrived. Shorter replies (PR #33) cut the speech stage by roughly 13% and are worth
doing, but no prompt change gets a whole turn near 2 s.

ADR 0004 already names the cheaper alternative to Pipecat streaming: start playing
as soon as the first sentence is spoken. This ADR works that idea out.

## Decision

Keep the HTTP turn loop and add an optional **streamed turn response**. Two phases,
each shippable alone.

**Phase 1: speak the reply in sentences.** The server splits the reply into
sentences, asks Kokoro for each one in order, and streams the result as it goes.
`POST /sessions/{id}/turns` stays exactly as it is. A new endpoint,
`POST /sessions/{id}/turns/stream`, takes the same input (the `audio` or `text`
form field) and returns `application/x-ndjson`: one JSON object per line, flushed
immediately. A separate path (Kiran's preference; Neha was fine with a flag)
makes the response type explicit and lets an app fall back to `/turns` on a 404
from an older server. Both routes share the code that runs before the stream.

1. `{"type": "turn", "turn_id", "transcript", "reply", "corrections"}`: the text
   and corrections, as soon as Claude has answered. The app can show them at once.
2. `{"type": "audio", "index": 0, "format": "mp3", "audio_base64": "..."}`, then
   index 1, 2 and so on, one per sentence.
3. `{"type": "done"}`.

**Rules for failures and disconnects**

1. Everything that can fail before the first line runs in the route, before the
   `StreamingResponse` is returned: the token and session checks, the upload
   limits and format, speech-to-text, the tutor call, and saving the turn. Any
   error there keeps its current status code (401, 404, 409, 413, 415, 422, 502,
   503), because nothing has been sent yet. Once the stream starts, FastAPI has
   already sent `200`, so the generator only does text-to-speech. A test checks
   that a tutor failure with the stream endpoint returns 503 and not a 200 with an error
   line.
2. The turn is saved before the first line is sent, as it is today.
   **The app never retries a stream once it has received the `turn` line:** the
   text is in hand, and a retry would repeat the learner's turn. A drop before
   the `turn` line has the same duplicate-turn risk as today's `/turns`. An
   `Idempotency-Key` header (a retry returns the stored turn) would fix it for
   both routes. It needs a stored key per turn and a migration, so it is a
   separate issue after phase 1, not part of it. (Server side done in #64: see
   `server/README.md`, "Safe retries". The app still has to send the header.)
3. If Kokoro fails for sentence 0, the server sends `{"type": "audio_error"}` right
   after the `turn` line, which matches today's "text without audio". If it
   fails for a later sentence, `audio_error` ends the stream. The app keeps the
   text and plays what it has.
4. `done` means "the audio is complete". A stream that ends without `done` or
   `audio_error` (the phone slept, the network changed) is handled by the app
   like `audio_error`: keep the text, play what arrived, show no error screen.
5. `index` is strictly increasing from 0. The app ignores a repeated or lower
   index and never replays a sentence after a gap.
6. If the app disconnects mid-stream, the turn is already saved, so nothing is
   lost, and the generator stops calling Kokoro when it is cancelled, so the CPU
   is not spent on audio nobody hears.

Each audio line carries its own `format`, so the format can change without a new
version. The first version uses MP3, as today. MP3 chunks may click at the joins,
so if that is audible on the phone, switch Kokoro to `pcm` or `wav` for streamed
sentences (the app plays them through an audio track) and keep `format` honest.

The app queues the sentences and plays them back to back, starting with the first.
Time to first sound becomes STT + Claude + text-to-speech of one short sentence,
about 1 s, so roughly 4 to 6 s on the same laptop instead of 6 to 9 s. That is a
real gain, but still not 2 s: Claude's own time is in the way.

**Phase 2: start speaking while Claude is still answering.** The reply field is
already the first field of the structured answer. Stream Claude's response, and as
soon as the first complete sentence of `reply` is available, start Kokoro on it
while the rest of the reply and the corrections are still being written. Time to
first sound then drops to STT + Claude's time to the first sentence + one sentence of
speech, which is the only route that can approach 2 s. It needs a streaming
structured-output parse with partial JSON, and an extra check that it still
validates the same schema. To be spiked before any commitment; the phase 1 wire
format does not change.

The default (non-streamed) response stays, so the CLI examples, the smoke test and
older app versions keep working. The app switches to the stream endpoint once it can play
queued sentences.

## Consequences

- No new infrastructure: no WebRTC, no second pipeline, no APK growth. The server
  gets a small sentence splitter (a first version splits on `.`, `?`, `!` followed
  by a space, and keeps abbreviations such as "Mr." together) and an async generator
  in place of one `speak` call.
- Kokoro on the CPU is the bottleneck. The sentences are spoken one after the other,
  not in parallel, because parallel requests would share the same CPU. Per-sentence
  calls cost a little extra overhead each, so the total speech time grows slightly
  while the time to first sound falls sharply. We will measure it, and keep the
  non-streamed path if it is not faster in practice.
- The app needs a playback queue (today `Player.play` plays one file). That is
  Kiran's work, in a separate issue, after the server side is merged.
- Voice quality can change at sentence joins (pauses, intonation). Judge it by ear
  on the laptop before making streaming the app's default.
- Raw learner audio is untouched: the upload and its storage stay as they are
  (ADR 0001 and 0002).
- The `turn_timing` log gets a `first_audio_ms` field, so the gain is measured the
  same way as the problem.
- Streaming the reply to the phone is separate from Pipecat. If we adopt Pipecat
  later (ADR 0004), this work is not wasted: sentence splitting and per-sentence
  speech are the same steps in that pipeline.

## To check before streaming is on by default

- **Every hop must flush.** The stream helps only if the first line reaches the
  phone before the last. Verify it on the real path (phone, `tailscale serve`,
  container), and on the Caddy profile too. `scripts/smoke.sh` gets a
  `curl -N` check of the stream endpoint so a regression is caught, and `docs/deploy.md`
  gets a line if any proxy needs a setting.
- **Android specifics** (for the Android issue): the Retrofit method needs
  `@Streaming`, or Retrofit reads the whole body before returning and the gain
  disappears. The OkHttp read timeout applies to each read, so a stream that
  sends a line every second is fine, but it must be longer than the slowest
  single sentence.
- **`first_audio_ms`** in `turn_timing` is the time until the first audio line is
  written. It is a server measure: the phone adds network and decoding time.
- **Splitter tests:** "Mr.", "e.g.", decimals ("3.5"), "...", a reply with no
  final punctuation, and a one-sentence reply.
- The logic lives outside the route, in `app/streaming.py`, so the route stays
  thin.

## Open questions for review

- NDJSON or Server-Sent Events? Neha: NDJSON is fine. Kiran to confirm for the app.
- the stream endpoint or a separate endpoint? A flag, because the work before the stream is
  shared (Neha agrees); revisit if the route gets hard to read.
- Phase 1 before the phase 2 spike? Yes: it helps today and does not constrain
  phase 2 (Neha agrees).

## As built: phase 2 (server side, 16 Dec)

- **Opt-in:** `POST /sessions/{id}/turns/stream?early=true`. Without it the phase 1 order
  (`turn`, then `audio` lines) is unchanged, so the app can switch when it is ready.
- **How:** `ClaudeTutor.respond_stream` streams the structured answer. `ReplyFieldReader`
  (`app/replystream.py`) decodes the `reply` field out of the partial JSON (escapes and
  surrogate pairs included, any chunk size). `early_events` cuts it into sentences: one is
  finished when a space follows its closing mark, or when the reply's closing quote arrives.
  Each sentence goes to Kokoro as soon as it is finished, one after the other, while Claude
  is still writing the corrections.
- **Wire order with `early=true`:** `audio` lines (each has `index`, `text`, `format`,
  `audio_base64`), then `turn` (same fields as before, sent once Claude has finished and the
  turn is saved), then `done`. `audio_error` appears once if speech fails; the text is still in
  `turn`. After the first sentence a tutor failure ends the stream with
  `{"type":"error","code"}` and nothing is saved. Before the first sentence it is an ordinary
  HTTP error with the usual codes.
- **The saved reply is the validated one.** The final answer is checked against the schema as
  a whole; if it holds more than was already spoken, the rest is spoken too.
- **Retry with an Idempotency-Key** that already has an answer is served in the usual order
  (`turn`, then audio), with no new Claude call.
- **If the app disconnects** mid-stream the Claude call is cancelled and the turn is not saved.
- **Not yet measured on real hardware.** Compare `first_audio_ms` with and without `early`
  on the laptop before the app depends on it.
- Reply text can reach the phone as audio before the corrections exist; the app should show
  the `turn` line when it arrives, not wait for it before playing.
- **App side (Kiran):** the Settings switch "Faster replies (experimental)" adds `?early=true`. The first
  `audio` line starts playback at once; the learner's words and the tutor's text appear when the `turn` line
  arrives, and the first-sound report waits for its `turn_id`. An `error` line after the first sentence stops
  the sound and shows the generic server message, with a retry that runs normally (nothing was saved). A
  retry whose key already has an answer comes in the phase 1 order, which the app also reads. Switch it on
  by default only after the laptop measurement.

## As built: acknowledgement clip (22 Dec, `EARLY_ACK`, off by default)

First phone test on Google (13 turns): speech-to-text 2.3 s, then Claude's first sentence 1.6 s
and Kokoro 0.85 s, so first audio came at a median of 5.2 s. Only the "Faster replies" path is
affected. With `EARLY_ACK=true` the server makes two short clips at start ("Mm-hm.", "Okay.";
24 Dec: the other four, such as "Let me think.", were dropped as awkward) with the tutor's voice and sends one the
moment speech-to-text has finished. None judges the answer, because Claude has not read it yet.

- The clip is the first `audio` line: `index` 0, `"ack": true`, no `text`. The real sentences
  start at index 1. The app already plays `audio` lines in index order and ignores `text`, so no
  app change is needed to hear it. `turn` still has the real reply and transcript only.
- Not played for a transcript under three words, so "Yes" or "Hello" gets none. Never the same
  clip twice in a row.
- A tutor failure before the first sentence can no longer be an HTTP error, because the stream
  has begun: it is an `error` line after the clip (the app handles that as after the first
  sentence; nothing is saved and a retry runs normally).
- `first_audio_ms` still means the first real sentence; the clip's time is `ack_ms` in the
  `turn_timing` log line. The app's own first-sound report will now measure the clip.
- Known gap: the app's Replay plays the downloaded audio lines, so it will start with the clip.
  Fix with Kiran if the clip is kept (skip lines with `"ack": true` when saving for replay).

24 Dec decision (#312): leave `EARLY_ACK` off. On the Google server (19 spoken turns) the clip is
ready after 1.6 s (median), but the first real sentence comes at 3.2 s (median, 6.4 s slowest), so
a gap of 1 to 3 s remains after the clip. The app's thinking look covers the wait. The switch and
code stay for a later test once the wait is short. A server `.env` override that sets
`EARLY_ACK=true` must be removed.
