"""Admin sign-in for a page that can change things: ADMIN_TOKEN, CSRF, audit log (ADR 0008)."""

import re

import pytest
from fastapi.testclient import TestClient
from pydantic import ValidationError

from app.config import Settings
from app.main import create_app

from .conftest import TOKEN

ADMIN = "Tq9rLw3zXv8mKd2pHs7nBc5yFj4aGe6u"


def make(tmp_path, fakes, **settings):
    transcriber, tutor, speaker = fakes
    config = Settings(api_token=TOKEN, data_dir=tmp_path, admin_enabled=True, **settings)
    return create_app(config, transcriber=transcriber, tutor=tutor, speaker=speaker)


def browser(app):
    return TestClient(app, base_url="http://localhost", follow_redirects=False)


def csrf_of(text: str) -> str:
    match = re.search(r'name="csrf" value="([^"]+)"', text)
    assert match, "no csrf field in the page"
    return match.group(1)


def test_admin_token_signs_in_and_api_token_no_longer_does(tmp_path, fakes):
    app = make(tmp_path, fakes, admin_token=ADMIN)
    with TestClient(app):
        b = browser(app)
        assert b.post("/admin/login", data={"token": TOKEN}).status_code == 401
        assert b.get("/admin").status_code == 303  # still signed out
        assert b.post("/admin/login", data={"token": ADMIN}).status_code == 303
        assert b.get("/admin").status_code == 200


def test_without_admin_token_the_api_token_signs_in_as_before(tmp_path, fakes):
    app = make(tmp_path, fakes)
    with TestClient(app):
        b = browser(app)
        assert b.post("/admin/login", data={"token": TOKEN}).status_code == 303
        assert b.get("/admin").status_code == 200


def test_admin_token_must_be_long_different_and_not_a_placeholder(tmp_path):
    base = {"api_token": TOKEN, "data_dir": tmp_path}
    for bad in (TOKEN, "short", "change-me-" + "x" * 30, "a" * 40):
        with pytest.raises(ValidationError):
            Settings(admin_token=bad, **base)
    assert Settings(admin_token=ADMIN, **base).admin_token == ADMIN
    assert Settings(**base).admin_token is None


def test_a_cookie_made_with_one_token_is_not_valid_for_another_server_key(tmp_path, fakes):
    first = make(tmp_path / "a", fakes, admin_token=ADMIN)
    second = make(tmp_path / "b", fakes, admin_token=ADMIN[::-1] + "Z")
    with TestClient(first), TestClient(second):
        b = browser(first)
        b.post("/admin/login", data={"token": ADMIN})
        cookie = b.cookies.get("admin_session", path="/admin")
        other = browser(second)
        other.cookies.set("admin_session", cookie, path="/admin")
        assert other.get("/admin").status_code == 303


def test_logout_needs_the_csrf_token_of_that_session(tmp_path, fakes):
    app = make(tmp_path, fakes, admin_token=ADMIN)
    with TestClient(app):
        a, b = browser(app), browser(app)
        a.post("/admin/login", data={"token": ADMIN})
        b.post("/admin/login", data={"token": ADMIN})
        mine = csrf_of(a.get("/admin").text)
        theirs = csrf_of(b.get("/admin").text)
        assert mine != theirs
        assert a.post("/admin/logout").status_code == 403  # no token
        assert a.post("/admin/logout", data={"csrf": "x" * 20}).status_code == 403
        assert a.post("/admin/logout", data={"csrf": theirs}).status_code == 403  # another's
        assert a.get("/admin").status_code == 200  # still signed in
        assert a.post("/admin/logout", data={"csrf": mine}).status_code == 303
        assert a.get("/admin").status_code == 303


def test_every_signed_in_page_has_a_csrf_field_in_its_forms(tmp_path, fakes):
    app = make(tmp_path, fakes, admin_token=ADMIN)
    with TestClient(app):
        b = browser(app)
        b.post("/admin/login", data={"token": ADMIN})
        for path in ("/admin", "/admin/people"):
            html = b.get(path).text
            assert html.count("<form") == html.count('name="csrf"'), path


def test_sign_in_and_out_are_written_to_the_audit_log_without_secrets(tmp_path, fakes):
    app = make(tmp_path, fakes, admin_token=ADMIN)
    with TestClient(app):
        b = browser(app)
        b.post("/admin/login", data={"token": "wrong" * 8})
        b.post("/admin/login", data={"token": ADMIN})
        b.post("/admin/logout", data={"csrf": csrf_of(b.get("/admin").text)})
        log = app.state.store.audit_log()
        assert [action for _at, action, _uid in log] == ["logout", "login", "login_failed"]
        assert all(uid is None for _at, _action, uid in log)


def test_the_audit_log_keeps_a_user_id_after_the_person_is_erased(tmp_path, fakes):
    app = make(tmp_path, fakes, admin_token=ADMIN)
    with TestClient(app):
        store = app.state.store
        uid = store.create_user("Temp Person")
        store.add_audit("invite", uid)
        store.for_user(uid).erase()
        assert [(a, u) for _t, a, u in store.audit_log()] == [("invite", uid)]


@pytest.mark.parametrize("blank", ["", "   "])
def test_a_blank_admin_token_means_view_only_and_the_server_still_starts(tmp_path, fakes, blank):
    # `ADMIN_TOKEN=` in .env, or ${ADMIN_TOKEN:-} through compose, must not stop the API
    assert Settings(api_token=TOKEN, data_dir=tmp_path, admin_token=blank).admin_token is None
    app = make(tmp_path, fakes, admin_token=blank)
    with TestClient(app):
        b = browser(app)
        assert b.post("/admin/login", data={"token": TOKEN}).status_code == 303
        assert "Add person" not in b.get("/admin/people").text


def test_admin_is_hidden_from_requests_without_the_tailscale_header(tmp_path, fakes):
    app = make(tmp_path, fakes, admin_token=ADMIN, admin_require_tailscale=True)
    with TestClient(app):
        outside = browser(app)
        for method, path in (
            ("GET", "/admin"),
            ("GET", "/admin/login"),
            ("POST", "/admin/login"),
            ("GET", "/admin/people"),
        ):
            response = outside.request(method, path, data={"token": ADMIN})
            assert response.status_code == 404, (method, path)
        assert outside.get("/health").status_code == 200  # the learner routes stay open
        inside = browser(app)
        inside.headers["Tailscale-User-Login"] = "owner@example.com"
        assert inside.post("/admin/login", data={"token": ADMIN}).status_code == 303
        assert inside.get("/admin").status_code == 200


def test_admin_answers_anyone_when_the_tailscale_switch_is_off(tmp_path, fakes):
    app = make(tmp_path, fakes)
    with TestClient(app):
        assert browser(app).get("/admin/login").status_code == 200
