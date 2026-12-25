"""Limits on who may send a body and how big it may be, applied before the route runs.

FastAPI reads a whole multipart upload into a temporary file before it looks at the token
or at our own size check, so a stranger could fill the disk. This middleware runs first:

- a request with a body to any route that needs a token is refused with 401 before a byte of
  the body is read, unless it carries a token that exists and is not switched off;
- a body over the route's limit is refused with 413, by Content-Length if it is given and
  while it streams in if it is not (or if it lies), so the temporary file is never larger
  than the limit.

- the admin pages can be kept to people on the owner's tailnet (`ADMIN_REQUIRE_TAILSCALE`): a
  request without the `Tailscale-User-Login` header gets 404. Tailscale Serve adds that header
  to requests from a signed-in tailnet device, removes any copy the caller sent, and does not
  add it to Funnel (public) requests, so with Funnel on the learner routes stay public and
  /admin answers only inside the tailnet.

It also holds `client_ip`, which says which address the redeem limiter should count.
"""

import asyncio
import ipaddress
import json
import re
from typing import Any

from starlette.types import ASGIApp, Message, Receive, Scope, Send

from . import auth

MAX_AUDIO_BYTES = 20 * 1024 * 1024  # about 10 minutes of 16 kHz mono WAV
MULTIPART_OVERHEAD = 64 * 1024
UPLOAD_LIMIT = MAX_AUDIO_BYTES + MULTIPART_OVERHEAD
SMALL_LIMIT = 256 * 1024  # profile, feedback, topic: text only
PUBLIC_LIMIT = 8 * 1024  # invite code, admin sign-in: tiny, and open to anyone

_UPLOAD_PATH = re.compile(r"^/sessions/[^/]+/turns(/stream)?$")
_PUBLIC_PATHS = {"/auth/redeem", "/admin/login", "/admin/logout"}
_BODY_METHODS = {"POST", "PUT", "PATCH", "DELETE"}


class BodyTooLarge(Exception):
    pass


def _reply(status: int, code: str, detail: str) -> list[Message]:
    body = json.dumps({"detail": detail, "code": code}).encode()
    return [
        {
            "type": "http.response.start",
            "status": status,
            "headers": [
                (b"content-type", b"application/json"),
                (b"content-length", str(len(body)).encode()),
                (b"connection", b"close"),
            ],
        },
        {"type": "http.response.body", "body": body},
    ]


class RequestGuard:
    """Pure ASGI middleware (no buffering): see the module text."""

    def __init__(self, app: ASGIApp) -> None:
        self.app = app

    @staticmethod
    def _limit(method: str, path: str) -> tuple[int, bool, str]:
        """(largest body, token needed before reading it, error code for a too-large body)"""
        if path in _PUBLIC_PATHS:
            return PUBLIC_LIMIT, False, "request_too_large"
        if path.startswith("/guide/"):  # the spoken guide of the pages before sign-in
            return PUBLIC_LIMIT, False, "request_too_large"
        if path.startswith("/admin"):  # the admin page signs in with a cookie
            return PUBLIC_LIMIT, False, "request_too_large"
        if method == "POST" and _UPLOAD_PATH.match(path):
            return UPLOAD_LIMIT, True, "audio_too_long"
        return SMALL_LIMIT, True, "request_too_large"

    async def _token_error(self, scope: Scope) -> tuple[int, str, str] | None:
        header = dict(scope["headers"]).get(b"authorization", b"").decode("latin-1")
        scheme, _, token = header.partition(" ")
        if scheme.lower() != "bearer" or not token.strip():
            return 401, "unauthorized", "Invalid or missing token"
        store = scope["app"].state.store
        info = await asyncio.to_thread(store.token_info, auth.hash_secret(token.strip()))
        if info is None:
            return 401, "unauthorized", "Invalid or missing token"
        if info.disabled:
            return 401, "user_disabled", "This account is off"
        return None

    @staticmethod
    def _admin_hidden(scope: Scope, path: str) -> bool:
        """True for an admin page asked for from outside the tailnet while that is required."""
        if path != "/admin" and not path.startswith("/admin/"):
            return False
        settings = getattr(scope["app"].state, "settings", None)
        if settings is not None and not settings.admin_require_tailscale:
            return False
        return b"tailscale-user-login" not in dict(scope["headers"])

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] != "http":
            await self.app(scope, receive, send)
            return
        method, path = scope["method"], scope["path"]
        if self._admin_hidden(scope, path):
            await self._send_all(send, _reply(404, "not_found", "Not Found"))
            return
        limit, needs_token, too_large = self._limit(method, path)
        headers = dict(scope["headers"])
        has_body = (
            method in _BODY_METHODS
            and headers.get(b"content-length", b"0") != b"0"
            or b"transfer-encoding" in headers
        )
        if has_body and needs_token:
            error = await self._token_error(scope)
            if error:
                await self._send_all(send, _reply(*error))
                return
        declared = headers.get(b"content-length")
        if declared is not None:
            try:
                too_big = int(declared) > limit
            except ValueError:
                too_big = True
            if too_big:
                await self._send_all(send, _reply(413, too_large, "Request is too large"))
                return

        seen = 0
        started = False
        exceeded = False
        replied = False

        async def counted_receive() -> Message:
            nonlocal seen, exceeded
            message = await receive()
            if message["type"] == "http.request":
                seen += len(message.get("body", b""))
                if seen > limit:
                    exceeded = True
                    raise BodyTooLarge
            return message

        async def tracked_send(message: Message) -> None:
            nonlocal started, replied
            if exceeded:
                # FastAPI turns the failed read into its own 400: say 413 instead, once.
                if not replied:
                    replied = True
                    await self._send_all(send, _reply(413, too_large, "Request is too large"))
                return
            if message["type"] == "http.response.start":
                started = True
            await send(message)

        try:
            await self.app(scope, counted_receive, tracked_send)
        except BodyTooLarge:
            if not started and not replied:
                await self._send_all(send, _reply(413, too_large, "Request is too large"))

    @staticmethod
    async def _send_all(send: Send, messages: list[Message]) -> None:
        for message in messages:
            await send(message)


DEFAULT_TRUSTED_PROXIES = "127.0.0.0/8,::1/128,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16"


def parse_networks(text: str) -> list[Any]:
    return [
        ipaddress.ip_network(part.strip(), strict=False) for part in text.split(",") if part.strip()
    ]


def client_ip(peer: str | None, forwarded_for: str | None, trusted: list[Any]) -> str:
    """The address to count for the redeem limiter.

    The forwarded header is believed only when the connection comes from a trusted proxy (the
    local Caddy or Tailscale, not the internet). Then the list is read from the right, skipping
    our own proxies: the first address that is not one of them is the caller. Anything that does
    not parse is ignored, so a made-up header cannot choose its own address.
    """
    if not peer:
        return "unknown"

    def inside(address: str) -> bool:
        try:
            ip = ipaddress.ip_address(address)
        except ValueError:
            return False
        return any(ip in network for network in trusted)

    if not inside(peer) or not forwarded_for:
        return peer
    for part in reversed([p.strip() for p in forwarded_for.split(",")]):
        try:
            ipaddress.ip_address(part)
        except ValueError:
            return peer  # a value we cannot read: do not guess
        if not inside(part):
            return part
    return peer
