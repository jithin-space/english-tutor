"""Tokens, invite codes and who is calling (ADR 0007).

Tokens and invite codes are random, so a fast SHA-256 is the right way to store them: only the
hash is in the database, and a lookup is by hash. Nothing here logs a secret."""

import base64
import hashlib
import secrets
import time
from collections import deque
from dataclasses import dataclass

REDEEM_FAILURES_PER_IP = 10
REDEEM_FAILURES_GLOBAL = 100
REDEEM_WINDOW_SECONDS = 600.0
INVALID_CODE_DELAY = 1.0
LAST_USED_EVERY_SECONDS = 60.0


def hash_secret(value: str) -> str:
    return hashlib.sha256(value.encode()).hexdigest()


def new_token() -> str:
    """256 random bits."""
    return secrets.token_urlsafe(32)


def new_invite_code() -> str:
    """128 random bits, as 26 letters and digits in groups of four: ABCD-EFGH-... A person may
    have to type it, so there is no -, _ or lower case to confuse."""
    raw = base64.b32encode(secrets.token_bytes(16)).decode().rstrip("=")
    return "-".join(raw[i : i + 4] for i in range(0, len(raw), 4))


def normalise_code(code: str) -> str:
    """What a person typed, without spaces or dashes, in upper case."""
    return "".join(ch for ch in code.upper() if ch.isalnum())


def hash_invite_code(code: str) -> str:
    return hash_secret(normalise_code(code))


@dataclass(frozen=True)
class AuthUser:
    id: int
    is_admin: bool
    display_name: str
    token_id: int


class LastUsed:
    """Decides when a token's `last_used` is written: at most once a minute per token, so a
    request is not a database write."""

    def __init__(self, clock=time.monotonic) -> None:  # type: ignore[no-untyped-def]
        self._clock = clock
        self._written: dict[int, float] = {}

    def due(self, token_id: int) -> bool:
        now = self._clock()
        last = self._written.get(token_id)
        if last is not None and now - last < LAST_USED_EVERY_SECONDS:
            return False
        self._written[token_id] = now
        return True


class RedeemLimiter:
    """Failed `/auth/redeem` tries: a cap per address and one for everyone together (behind a
    proxy every caller can share one address, so the global cap is the one that always holds)."""

    def __init__(self, clock=time.monotonic) -> None:  # type: ignore[no-untyped-def]
        self._clock = clock
        self._by_ip: dict[str, deque[float]] = {}
        self._all: deque[float] = deque()

    def _trim(self, tries: deque[float]) -> None:
        horizon = self._clock() - REDEEM_WINDOW_SECONDS
        while tries and tries[0] < horizon:
            tries.popleft()

    def blocked(self, ip: str) -> bool:
        self._trim(self._all)
        tries = self._by_ip.get(ip)
        if tries is not None:
            self._trim(tries)
            if not tries:
                del self._by_ip[ip]
                tries = None
        return len(self._all) >= REDEEM_FAILURES_GLOBAL or (
            tries is not None and len(tries) >= REDEEM_FAILURES_PER_IP
        )

    def failed(self, ip: str) -> None:
        now = self._clock()
        self._all.append(now)
        self._by_ip.setdefault(ip, deque()).append(now)
