"""Add a person from the admin page, then show the invite once (issue 322, ADR 0008).

Three steps, each its own form with a CSRF token: the name and an optional daily limit; a
confirm window that names the person; and the invite screen with the QR code, the one-tap link
and the email text. Nothing is sent from here and no email address is stored: the operator
pastes the text into their own mail app. The code is shown on the one response that makes it:
a reload, or a second send of the same form, makes nothing and shows no code.

Only exists when ADMIN_TOKEN is set; otherwise these addresses answer 404."""

import base64
import io
import secrets
import time
from collections.abc import Callable
from datetime import UTC, datetime, timedelta

from fastapi import APIRouter, Form, Request
from fastapi.responses import Response

from . import auth
from .admin_cli import connect_link, join_link
from .config import Settings
from .join import DOWNLOAD_URL
from .schemas import validate_person_name
from .store import Store

LIMIT_MAX = 10_000
ONCE_SECONDS = 15 * 60

EMAIL_TEXT = """Subject: Your Lilibo test invite

Hi {name},

Thanks for helping test Lilibo, a free English speaking coach.

1. Install the app: {install_link}
   Android may ask you to allow installs from this source.
2. On the same phone, tap this link to join: {join_link}
   (If the link does not open the app, open Lilibo, tap "Join", and scan the QR code, or type the code.)
   Code: {code}
   Server: {server}

The code works once and expires on {expiry_date} ({days} days).
You will see a short privacy note first. The app doesn't store your email address. I use it only to send you this invite and news about the test.

Reply to this mail if anything breaks.
"""  # noqa: E501 (Divya's text, kept as written)

COPY_JS = """document.addEventListener("click", function (event) {
  var button = event.target.closest("[data-copy]");
  if (!button) return;
  var source = document.getElementById(button.getAttribute("data-copy"));
  if (!source) return;
  var text = source.value !== undefined ? source.value : source.textContent;
  var done = function () { button.textContent = button.getAttribute("data-done"); };
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(text).then(done, function () { pick(source); });
  } else { pick(source); }
});
function pick(source) {  // no clipboard on plain http: select the text so it can be copied by hand
  if (source.select) { source.select(); return; }
  var range = document.createRange();
  range.selectNodeContents(source);
  var selection = window.getSelection();
  selection.removeAllRanges();
  selection.addRange(range);
}
"""

INVITE_CSP = (
    "default-src 'none'; script-src 'self'; style-src 'unsafe-inline'; img-src data:; "
    "form-action 'self'; frame-ancestors 'none'"
)


def email_text(name: str, code: str, server: str, expires: datetime, days: int, link: str) -> str:
    return EMAIL_TEXT.format(
        name=name.split()[0],
        install_link=DOWNLOAD_URL,
        join_link=link,
        code=code,
        server=server,
        expiry_date=f"{expires:%d %b %Y}",
        days=days,
    )


def qr_data_uri(link: str) -> str:
    """The QR code as an inline SVG, so no image file and no script is needed."""
    import qrcode
    from qrcode.image.svg import SvgPathImage

    qr = qrcode.QRCode(border=2)
    qr.add_data(link)
    qr.make(fit=True)
    out = io.BytesIO()
    qr.make_image(image_factory=SvgPathImage).save(out)
    return "data:image/svg+xml;base64," + base64.b64encode(out.getvalue()).decode()


def issue_invite(
    page: Callable[..., Response],
    request: Request,
    store: Store,
    settings: Settings,
    now: datetime,
    user_id: int,
    name: str,
) -> Response:
    """Makes a code for this person, writes the audit line and shows the code once. Any code
    of theirs that is still unused stops working (a new code replaces it)."""
    now = now.astimezone(UTC)
    store.close_open_invites(user_id, now)
    code = auth.new_invite_code()
    expires = now + timedelta(days=settings.invite_days)
    store.create_invite(user_id, auth.hash_invite_code(code), expires)
    store.add_audit("invite", user_id)
    server = (settings.public_url or "").rstrip("/")
    link = join_link(server, code) if server else None
    email = email_text(name, code, server, expires, settings.invite_days, link) if link else None
    response = page(
        "invite",
        request=request,
        person=name,
        code=code,
        link=link,
        qr=qr_data_uri(connect_link(server, code)) if server else None,
        email=email,
        days=settings.invite_days,
    )
    response.headers["Content-Security-Policy"] = INVITE_CSP
    return response


def parse_limit(raw: str) -> tuple[int | None, str | None]:
    """(limit, error). An empty box means the usual limit."""
    raw = raw.strip()
    if not raw:
        return None, None
    if not raw.isdigit() or not 1 <= int(raw) <= LIMIT_MAX:
        return None, f"The daily limit is a number from 1 to {LIMIT_MAX}, or leave it empty."
    return int(raw), None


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
    """Adds the routes. `once` tokens make each confirm form work one time."""
    once: dict[str, float] = {}

    def fresh_once() -> str:
        now = time.monotonic()
        for key in [k for k, t in once.items() if t < now]:
            del once[key]
        token = secrets.token_urlsafe(18)
        once[token] = now + ONCE_SECONDS
        return token

    def gate(request: Request, csrf: str | None) -> Response | None:
        """The answer to send when the caller may not do this, else None."""
        if not signed_in(request):
            return go("/admin/login")
        if csrf is not None and csrf_failed(request, csrf):
            return page("forbidden", 403)
        return None

    @router.get("/people/new")
    async def new_person_form(request: Request) -> Response:
        if (refused := gate(request, None)) is not None:
            return refused
        return page("newperson", request=request, error=None, person="", limit="")

    @router.post("/people/new")
    async def new_person_check(
        request: Request,
        csrf: str = Form(default=""),
        name: str = Form(default=""),
        limit: str = Form(default=""),
    ) -> Response:
        if (refused := gate(request, csrf)) is not None:
            return refused
        error: str | None = None
        clean = name
        try:
            clean = validate_person_name(name)
        except ValueError as exc:
            error = str(exc)
        daily, limit_error = parse_limit(limit)
        error = error or limit_error
        if error:
            return page(
                "newperson", 422, request=request, error=error, person=name[:80], limit=limit[:8]
            )
        return page(
            "confirmperson",
            request=request,
            person=clean,
            limit=daily,
            once=fresh_once(),
            days=settings.invite_days,
        )

    @router.post("/people/new/confirm")
    async def new_person_make(
        request: Request,
        csrf: str = Form(default=""),
        name: str = Form(default=""),
        limit: str = Form(default=""),
        token: str = Form(default=""),
    ) -> Response:
        if (refused := gate(request, csrf)) is not None:
            return refused
        try:
            clean = validate_person_name(name)
        except ValueError:
            return go("/admin/people/new")
        daily, limit_error = parse_limit(limit)
        if limit_error:
            return go("/admin/people/new")
        if once.pop(token, 0.0) < time.monotonic():
            # A reload or a second tap: the first one already made the invite and showed it.
            return page("invitegone", request=request)
        store: Store = request.app.state.store
        user_id = store.create_user(clean)
        if daily is not None:
            store.set_daily_limit(user_id, daily)
        return issue_invite(page, request, store, settings, clock(), user_id, clean)

    @router.get("/copy.js")
    async def copy_script() -> Response:
        return Response(
            COPY_JS,
            media_type="text/javascript",
            headers={"Cache-Control": "no-cache", "X-Content-Type-Options": "nosniff"},
        )
