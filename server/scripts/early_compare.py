"""Compares time to first sound with and without `?early=true` against a running server.

For judging ADR 0005 phase 2 on real hardware (issue #28). It sends the same typed learner
sentences to `/turns/stream` in both modes, alternating, and times how long each takes to
deliver its first `audio` line. Typed text skips speech-to-text, so the numbers are Claude
plus Kokoro, which is what `early` changes; add the laptop's STT time (about 2 to 4 s) to
think in terms of a spoken turn.

It runs as a throwaway person, never as you: the sentences contain made-up facts, and ending
a session adds facts to a profile, mistakes to the error log and a day to the streak. So make
an invite code for a new person first, inside the server's container:

    docker compose exec api python -m app.admin invite "Speed test"

(it prints the code once; note the user id it prints). Then, from any machine that can reach
the server (needs `httpx`, installed with the server's dependencies):

    INVITE_CODE=<code> python scripts/early_compare.py https://debian.tail688b23.ts.net [N]

The code is used once and the script prints no token, no code and none of the sentences.
Afterwards turn that person off: `docker compose exec api python -m app.admin disable <id>`.

It makes real, paid Claude calls (about 2 x N short turns, default 12) and real Kokoro calls.
The turns do appear in the admin numbers (`/metrics/performance`, `/metrics/cost`, the
dashboard) under that person; the script prints its user id and both session ids, so filter
with `?user_id=<id>` or `?session_id=<id>`, or leave them out when reading the real numbers.

Read the result with the medians, not one run: Claude and Kokoro times vary. It prints, per
mode, the time to the first audio line and to `done` for each turn, then median, min and max.
Speed gain = median first audio (plain) minus median first audio (early).
"""

import json
import os
import statistics
import sys
import time

import httpx

SENTENCES = [
    "Yesterday I go to office and we discuss about the new project with client.",
    "The client want a mobile app for their delivery team, it should works offline.",
    "We are planning to use Kotlin and a small Python server.",
    "I am little worried because the deadline is very tight.",
    "My manager is agree with me, we will reduce the scope.",
    "On weekends I like to go for a walk with my family near the river.",
    "Last year I was travel to Germany for a conference about open source.",
    "I want to speak more fluently when I present to the clients.",
    "Can you tell me more about how to sound confident in meetings?",
    "Today I am feeling tired but I want to practise for ten minutes.",
    "We have a release on Friday and I need to explain the changes to the team.",
    "My sister is living in Bangalore since two years.",
]


Row = tuple[float | None, float, int, bool]


def timed_turn(client: httpx.Client, base: str, session: str, text: str, early: bool) -> Row:
    """Returns (seconds to the first audio line, seconds to done, sentences, ok)."""
    url = f"{base}/sessions/{session}/turns/stream" + ("?early=true" if early else "")
    started = time.monotonic()
    first = None
    sentences = 0
    ok = False
    with client.stream("POST", url, data={"text": text}) as response:
        if response.status_code != 200:
            print(f"  (the server answered HTTP {response.status_code})")
            return None, time.monotonic() - started, 0, False
        for line in response.iter_lines():
            if not line:
                continue
            kind = json.loads(line).get("type")
            if kind == "audio":
                sentences += 1
                if first is None:
                    first = time.monotonic() - started
            elif kind == "done":
                ok = True
    return first, time.monotonic() - started, sentences, ok


def summary(name: str, rows: list[Row]) -> None:
    firsts = [r[0] for r in rows if r[0] is not None and r[3]]
    totals = [r[1] for r in rows if r[3]]
    if not firsts:
        print(f"{name}: no successful turns")
        return
    print(
        f"{name:6} first audio  median {statistics.median(firsts):.2f} s  "
        f"min {min(firsts):.2f}  max {max(firsts):.2f}   "
        f"to done  median {statistics.median(totals):.2f} s   ({len(firsts)}/{len(rows)} ok)"
    )


def sign_in(client: httpx.Client, base: str, code: str) -> tuple[str, int]:
    """Trades the one-time invite code for this script's own token."""
    reply = client.post(f"{base}/auth/redeem", json={"code": code, "device_name": "speed test"})
    if reply.status_code != 200:
        print(f"The invite code was refused (HTTP {reply.status_code}). Make a new one.")
        raise SystemExit(1)
    body = reply.json()
    return body["token"], body["user_id"]


def main() -> int:
    if len(sys.argv) < 2 or "INVITE_CODE" not in os.environ:
        print(__doc__)
        return 2
    base = sys.argv[1].rstrip("/")
    count = min(int(sys.argv[2]) if len(sys.argv) > 2 else 12, len(SENTENCES))
    results: dict[str, list[Row]] = {"plain": [], "early": []}
    sessions: dict[str, str] = {}
    with httpx.Client(timeout=httpx.Timeout(120.0)) as client:
        token, user_id = sign_in(client, base, os.environ["INVITE_CODE"])
        client.headers["Authorization"] = f"Bearer {token}"
        print(f"Throwaway person: user {user_id}")
        try:
            for mode in results:
                reply = client.post(f"{base}/sessions")
                reply.raise_for_status()
                sessions[mode] = reply.json()["session_id"]
            print(f"Sessions: plain {sessions['plain']}, early {sessions['early']}\n")
            print("turn  plain first/done      early first/done")
            for number, text in enumerate(SENTENCES[:count]):
                # Alternate who goes first, so a warm cache does not always favour one mode.
                order = ["plain", "early"] if number % 2 == 0 else ["early", "plain"]
                got = {}
                for mode in order:
                    got[mode] = timed_turn(client, base, sessions[mode], text, mode == "early")
                    results[mode].append(got[mode])
                cells = []
                for mode in ("plain", "early"):
                    first, total, _, ok = got[mode]
                    shown = (
                        f"{first:5.2f} / {total:5.2f}" if first is not None and ok else "  failed  "
                    )
                    cells.append(shown)
                print(f"{number + 1:3}   {cells[0]}        {cells[1]}")
        finally:
            for session in sessions.values():
                client.post(f"{base}/sessions/{session}/end")
    print()
    summary("plain", results["plain"])
    summary("early", results["early"])
    return 0


if __name__ == "__main__":
    sys.exit(main())
