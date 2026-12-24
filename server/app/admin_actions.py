"""Actions on one person from the admin page (issue 238, ADR 0008).

New invite code, change the daily limit, turn off or on, and sign out their phone. Each one
asks first: a window that names the person and says what will happen. The second step carries a
one-time token, so a reload or a second tap does nothing. Every action is written to the audit
log (the kind and the user id, never a name or text). Only exists when ADMIN_TOKEN is set."""

import secrets
import time
from collections.abc import Callable
from datetime import datetime

from fastapi import APIRouter, Form, Request
from fastapi.responses import Response

from .admin_invite import issue_invite, parse_limit
from .config import Settings
from .store import Store

ONCE_SECONDS = 15 * 60
ACTIONS = ("invite", "limit", "off", "on", "signout")
DONE = {
    "limit": "The daily limit was changed.",
    "off": "Turned off. They cannot talk until you turn them on.",
    "on": "Turned on.",
    "signout": "Signed out.",
    "signout_none": "There was no phone to sign out.",
    "again": "That was already done.",
}


def describe(action: str, name: str, limit: int | None, usual: int) -> tuple[str, str, str] | None:
    """(question, what happens, button) for the confirm window, or None for a bad action."""
    match action:
        case "invite":
            return (
                f"Make a new invite for {name}?",
                "The old code stops working. The new code is shown once, on the next page.",
                "Make new invite",
            )
        case "limit":
            if limit is None:
                value = f"the usual limit ({usual} turns a day)"
            elif limit == 0:
                value = "no limit"
            else:
                value = f"{limit} turns a day"
            return (f"Change {name}'s daily limit to {value}?", "It counts from today.", "Change")
        case "off":
            return (f"Turn off {name}?", "They cannot talk until you turn them on.", "Turn off")
        case "on":
            return (f"Turn on {name}?", "They can talk again.", "Turn on")
        case "signout":
            return (
                f"Sign out {name}'s phone?",
                "The phone is signed out at once. They need a new invite code to come back.",
                "Sign out the phone",
            )
    return None


def register(
    router: APIRouter,
    settings: Settings,
    *,
    page: Callable[..., Response],
    go: Callable[[str], Response],
    signed_in: Callable[[Request], bool],
    csrf_failed: Callable[[Request, str], bool],
    clock: Callable[[], datetime],
) -> None:
    once: dict[str, float] = {}

    def fresh_once() -> str:
        now = time.monotonic()
        for key in [k for k, t in once.items() if t < now]:
            del once[key]
        token = secrets.token_urlsafe(18)
        once[token] = now + ONCE_SECONDS
        return token

    def gate(request: Request, csrf: str) -> Response | None:
        if not signed_in(request):
            return go("/admin/login")
        if csrf_failed(request, csrf):
            return page("forbidden", 403)
        return None

    def read(
        request: Request, user_id: str, action: str, limit: str
    ) -> tuple[Store, int, str, int | None] | Response:
        """The store, id, name and parsed limit, or the page to answer with."""
        store: Store = request.app.state.store
        name = store.user_name(int(user_id)) if user_id.isdigit() else None
        if name is None:
            return page("notfound", 404)
        if action not in ACTIONS:
            return go(f"/admin/people/{user_id}")
        value, error = parse_limit(limit) if action == "limit" else (None, None)
        if action == "limit" and (error or limit.strip() == "0"):
            if limit.strip() != "0":
                return go(f"/admin/people/{user_id}?done=badlimit")
            value = 0
        return store, int(user_id), name, value

    @router.post("/people/{user_id}/ask")
    async def ask(
        request: Request,
        user_id: str,
        csrf: str = Form(default=""),
        action: str = Form(default=""),
        limit: str = Form(default=""),
    ) -> Response:
        if (refused := gate(request, csrf)) is not None:
            return refused
        found = read(request, user_id, action, limit)
        if isinstance(found, Response):
            return found
        _store, uid, name, value = found
        text = describe(action, name, value, settings.user_daily_turn_limit)
        assert text is not None
        question, detail, button = text
        return page(
            "confirmaction",
            request=request,
            uid=uid,
            action=action,
            limit="" if value is None else str(value),
            question=question,
            detail=detail,
            button=button,
            red=action == "signout",
            once=fresh_once(),
        )

    @router.post("/people/{user_id}/do")
    async def do(
        request: Request,
        user_id: str,
        csrf: str = Form(default=""),
        action: str = Form(default=""),
        limit: str = Form(default=""),
        token: str = Form(default=""),
    ) -> Response:
        if (refused := gate(request, csrf)) is not None:
            return refused
        found = read(request, user_id, action, limit)
        if isinstance(found, Response):
            return found
        store, uid, name, value = found
        if once.pop(token, 0.0) < time.monotonic():
            return go(f"/admin/people/{uid}?done=again")
        done = action
        match action:
            case "invite":
                return issue_invite(page, request, store, settings, clock(), uid, name)
            case "limit":
                store.set_daily_limit(uid, value)
                store.add_audit("limit:default" if value is None else f"limit:{value}", uid)
            case "off" | "on":
                store.set_disabled(uid, action == "off")
                store.add_audit("disable" if action == "off" else "enable", uid)
            case "signout":
                count = store.revoke_user_tokens(uid)
                store.add_audit("signout", uid)
                done = "signout" if count else "signout_none"
        return go(f"/admin/people/{uid}?done={done}")
