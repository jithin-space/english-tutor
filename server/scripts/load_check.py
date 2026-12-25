"""Load check (issue 115): several talks at the same time on a real server.

It makes real, paid Claude calls and stops at a fixed number of them (default 36, roughly
$0.25 to $0.35 on Sonnet). Run it on the server, from `server/`, with a test person's invite
code (never the owner's token) and only while nobody else is in a talk:

    docker compose exec -T api python -m app.admin invite "load test"     # prints a code
    docker compose exec -T -e LOAD_INVITE_CODE=<code> api python - < scripts/load_check.py

What it does: pairs as that test person, accepts the notice, makes about ten spoken answers
with the server's own voice (`POST /speak`, turned into 16 kHz WAV), then runs a short talk
alone as a baseline, then three talks at once, each with real audio turns (speech to text,
Claude, voice). It prints, for the baseline and for the parallel run, the median and slowest
time to the learner's words (upload and speech to text), to the first sound of the reply and
for the whole turn, and counts the errors by code.

It never prints a token, an invite code, a transcript or a reply: only numbers and error codes.
The talks are left open (ending them would pay for summaries). Afterwards turn the test person
off: `docker compose exec api python -m app.admin disable <id>`.

Settings, all optional environment variables: LOAD_BASE_URL (default http://127.0.0.1:8000),
LOAD_TOKEN (instead of LOAD_INVITE_CODE), LOAD_TALKS (3), LOAD_TURNS (10), LOAD_BASELINE_TURNS
(2), LOAD_MAX_PAID (36), LOAD_PAUSE_SECONDS (2.0, the think time between answers),
LOAD_CONSENT_VERSION (the server's CONSENT_VERSION, 3).
"""

import asyncio
import base64
import io
import json
import os
import statistics
import sys
import time
import uuid
import wave
from collections import Counter
from dataclasses import dataclass, field

import httpx

BASE_URL = os.environ.get("LOAD_BASE_URL", "http://127.0.0.1:8000").rstrip("/")
TALKS = int(os.environ.get("LOAD_TALKS", "3"))
TURNS = int(os.environ.get("LOAD_TURNS", "10"))
BASELINE_TURNS = int(os.environ.get("LOAD_BASELINE_TURNS", "2"))
MAX_PAID = int(os.environ.get("LOAD_MAX_PAID", "36"))
PAUSE = float(os.environ.get("LOAD_PAUSE_SECONDS", "2.0"))
CONSENT_VERSION = int(os.environ.get("LOAD_CONSENT_VERSION", "3"))

# Plain test sentences. They are the same for every run and are never printed.
SENTENCES = [
    "Yesterday I go to office and I meet my manager about the new project.",
    "I am working on this project since three weeks and it is very interesting.",
    "My friend give me a advice about my job, and I think it was good.",
    "Last weekend we discuss about the plan for the trip to the mountains.",
    "I like to cook dinner for my family, but I do not have much time on weekdays.",
    "Can you tell me how I can improve my speaking in meetings with the customers?",
    "Today the weather is very nice, so I walked to the market and bought some fruits.",
    "In my company we are using Python and JavaScript to build small tools for clients.",
    "I want to speak English more confident, because I have a presentation next month.",
    "After the work I usually read a book or I watch a film with my wife.",
]


@dataclass
class Paid:
    """The paid calls made so far. A talk asks before each one; at the limit it stops."""

    limit: int
    used: int = 0

    def take(self) -> bool:
        if self.used >= self.limit:
            return False
        self.used += 1
        return True


@dataclass
class Timings:
    heard: list[float] = field(default_factory=list)  # upload + speech to text
    first_sound: list[float] = field(default_factory=list)
    whole: list[float] = field(default_factory=list)
    errors: Counter[str] = field(default_factory=Counter)
    turns: int = 0


def to_wav(audio: bytes) -> bytes:
    """Any audio PyAV can read (the voice gives MP3) as 16 kHz mono WAV, which turns accept."""
    import av  # installed with faster-whisper

    out = io.BytesIO()
    resampler = av.AudioResampler(format="s16", layout="mono", rate=16000)
    with av.open(io.BytesIO(audio)) as container, wave.open(out, "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(16000)
        for frame in container.decode(audio=0):
            for piece in resampler.resample(frame):
                wav.writeframes(bytes(piece.planes[0])[: piece.samples * 2])
    return out.getvalue()


def summary(values: list[float]) -> str:
    if not values:
        return "no data"
    return (
        f"median {statistics.median(values):.1f} s, slowest {max(values):.1f} s (n={len(values)})"
    )


def report(title: str, timings: Timings) -> None:
    print(f"\n{title}: {timings.turns} turns")
    print(f"  words heard (upload + speech to text): {summary(timings.heard)}")
    print(f"  first sound of the reply:              {summary(timings.first_sound)}")
    print(f"  whole turn:                            {summary(timings.whole)}")
    errors = ", ".join(f"{code} x{n}" for code, n in sorted(timings.errors.items()))
    print(f"  errors: {errors or 'none'}")


def error_code(response: httpx.Response) -> str:
    try:
        code = response.json().get("code")
    except ValueError:
        code = None
    return f"http_{response.status_code}" + (f"/{code}" if isinstance(code, str) else "")


async def pair(client: httpx.AsyncClient) -> dict[str, str]:
    """Headers for the test person. The token is never printed."""
    token = os.environ.get("LOAD_TOKEN")
    if not token:
        code = os.environ.get("LOAD_INVITE_CODE")
        if not code:
            sys.exit("Set LOAD_INVITE_CODE (or LOAD_TOKEN) for a test person.")
        response = await client.post("/auth/redeem", json={"code": code, "device_name": "load"})
        if response.status_code != 200:
            sys.exit(f"Pairing failed: {error_code(response)}")
        token = response.json()["token"]
    headers = {"Authorization": f"Bearer {token}"}
    me = await client.get("/me", headers=headers)
    if me.status_code != 200:
        sys.exit(f"Could not read the profile: {error_code(me)}")
    if not me.json().get("consent_version"):
        agreed = await client.post(
            "/me/consent",
            headers=headers,
            json={"version": CONSENT_VERSION, "adult_confirmed": True},
        )
        if agreed.status_code != 204:
            sys.exit(f"Could not accept the notice: {error_code(agreed)}")
    return headers


async def make_recordings(client: httpx.AsyncClient, headers: dict[str, str]) -> list[bytes]:
    """The test sentences as WAV, from the server's own voice. Voice only, no Claude call."""
    wavs = []
    for text in SENTENCES:
        response = await client.post("/speak", headers=headers, json={"text": text})
        if response.status_code != 200:
            sys.exit(f"The voice did not answer: {error_code(response)}")
        wavs.append(to_wav(base64.b64decode(response.json()["audio_base64"])))
    return wavs


async def one_turn(
    client: httpx.AsyncClient,
    headers: dict[str, str],
    session_id: str,
    audio: bytes,
    timings: Timings,
) -> None:
    """One spoken turn the way the app sends it: streamed, with the learner's words first."""
    started = time.monotonic()
    heard = first_sound = None
    sent = {**headers, "X-Stream-Heard": "1", "Idempotency-Key": uuid.uuid4().hex}
    try:
        async with client.stream(
            "POST",
            f"/sessions/{session_id}/turns/stream",
            params={"early": "true"},
            headers=sent,
            files={"audio": ("answer.wav", audio, "audio/wav")},
        ) as response:
            if response.status_code != 200:
                await response.aread()
                timings.errors[error_code(response)] += 1
                return
            done = False
            async for line in response.aiter_lines():
                if not line.strip():
                    continue
                kind = _line_type(line)
                at = time.monotonic() - started
                if kind == "heard" and heard is None:
                    heard = at
                elif kind == "audio" and first_sound is None:
                    first_sound = at
                elif kind == "error":
                    timings.errors["stream_error"] += 1
                    return
                elif kind == "done":
                    done = True
            if not done:
                timings.errors["stream_cut_short"] += 1
                return
    except httpx.HTTPError as exc:
        timings.errors[f"network_{type(exc).__name__}"] += 1
        return
    timings.turns += 1
    timings.whole.append(time.monotonic() - started)
    if heard is not None:
        timings.heard.append(heard)
    if first_sound is not None:
        timings.first_sound.append(first_sound)


def _line_type(line: str) -> str:
    try:
        value = json.loads(line)
    except ValueError:
        return "unreadable"
    return str(value.get("type")) if isinstance(value, dict) else "unreadable"


async def talk(
    client: httpx.AsyncClient,
    headers: dict[str, str],
    recordings: list[bytes],
    turns: int,
    paid: Paid,
    timings: Timings,
    offset: int,
) -> None:
    """One talk: start it, then answer `turns` times, each call counted before it is made."""
    if not paid.take():
        return
    response = await client.post("/sessions", headers=headers, json={"minutes": 15})
    if response.status_code != 201 and response.status_code != 200:
        timings.errors[error_code(response)] += 1
        return
    session_id = response.json()["session_id"]
    for number in range(turns):
        if not paid.take():
            timings.errors["stopped_at_paid_limit"] += 1
            return
        await one_turn(
            client, headers, session_id, recordings[(offset + number) % len(recordings)], timings
        )
        await asyncio.sleep(PAUSE)


async def main() -> None:
    paid = Paid(MAX_PAID)
    timeout = httpx.Timeout(120.0, connect=10.0)
    async with httpx.AsyncClient(base_url=BASE_URL, timeout=timeout) as client:
        health = await client.get("/health")
        if health.status_code != 200:
            sys.exit(f"The server at {BASE_URL} is not healthy: {error_code(health)}")
        headers = await pair(client)
        recordings = await make_recordings(client, headers)
        print(f"Ready: {len(recordings)} spoken answers, paid-call limit {MAX_PAID}.")

        alone = Timings()
        await talk(client, headers, recordings, BASELINE_TURNS, paid, alone, 0)
        report("Alone (baseline)", alone)

        together = Timings()
        started = time.monotonic()
        await asyncio.gather(
            *(
                talk(client, headers, recordings, TURNS, paid, together, offset * 3)
                for offset in range(TALKS)
            )
        )
        report(f"{TALKS} talks at once", together)
        print(f"\nWall time of the parallel run: {time.monotonic() - started:.0f} s")
        print(f"Paid calls used: {paid.used} of {paid.limit}")
        print("Turn the test person off when you are done (app.admin disable <id>).")


if __name__ == "__main__":
    asyncio.run(main())
