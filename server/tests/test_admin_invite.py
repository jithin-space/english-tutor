"""Add a person from the admin page and show the invite once (issue 322)."""

import html
import re
from datetime import UTC, datetime, timedelta

import pytest
from fastapi.testclient import TestClient

from app import auth
from app.config import Settings
from app.main import create_app

from .conftest import TOKEN
from .test_admin_security import ADMIN, csrf_of

SERVER = "https://lilibo.example"


def make(tmp_path, fakes, **settings):
    transcriber, tutor, speaker = fakes
    config = Settings(api_token=TOKEN, data_dir=tmp_path, admin_enabled=True, **settings)
    return create_app(config, transcriber=transcriber, tutor=tutor, speaker=speaker)


@pytest.fixture
def app(tmp_path, fakes):
    app = make(tmp_path, fakes, admin_token=ADMIN, public_url=SERVER)
    with TestClient(app):
        yield app


def admin(app):
    b = TestClient(app, base_url="http://localhost", follow_redirects=False)
    assert b.post("/admin/login", data={"token": ADMIN}).status_code == 303
    return b


def check(b, name="Maya Rao", limit="", csrf=None):
    token = csrf if csrf is not None else csrf_of(b.get("/admin/people/new").text)
    return b.post("/admin/people/new", data={"csrf": token, "name": name, "limit": limit})


def confirm_fields(page_text):
    found = re.findall(r'name="(\w+)"\s+value="([^"]*)"', page_text)
    return {key: html.unescape(value) for key, value in found}


def make_invite(b, name="Maya Rao", limit=""):
    page = check(b, name, limit)
    assert page.status_code == 200, page.text
    return b.post("/admin/people/new/confirm", data=confirm_fields(page.text)), page


def code_of(page_text):
    return re.search(r'id="code">([A-Z2-7-]+)<', page_text).group(1)


def test_without_admin_token_there_is_no_add_person(tmp_path, fakes):
    app = make(tmp_path, fakes)
    with TestClient(app):
        b = TestClient(app, base_url="http://localhost", follow_redirects=False)
        b.post("/admin/login", data={"token": TOKEN})
        assert "Add person" not in b.get("/admin/people").text
        assert b.get("/admin/people/new").status_code == 404
        assert b.post("/admin/people/new/confirm").status_code in (404, 405)


def test_the_people_page_offers_add_person_and_every_step_needs_the_sign_in(app):
    b = admin(app)
    assert "+ Add person" in b.get("/admin/people").text
    out = TestClient(app, base_url="http://localhost", follow_redirects=False)
    assert out.get("/admin/people/new").headers["location"] == "/admin/login"
    for path in ("/admin/people/new", "/admin/people/new/confirm"):
        r = out.post(path, data={"name": "Maya", "csrf": "x"})
        assert r.status_code == 303 and r.headers["location"] == "/admin/login"


def test_every_step_refuses_a_missing_or_wrong_csrf_token(app):
    b = admin(app)
    assert check(b, csrf="nope").status_code == 403
    assert b.post("/admin/people/new", data={"name": "Maya"}).status_code == 403
    assert (
        b.post("/admin/people/new/confirm", data={"name": "Maya", "token": "t"}).status_code == 403
    )
    assert not app.state.store.list_users()[1:]  # nobody was made


@pytest.mark.parametrize("name", ["", "   ", "Maya 2", "Maya😀", "a" * 41, "<b>Maya</b>", "12"])
def test_a_name_with_numbers_symbols_or_the_wrong_length_is_refused(app, name):
    r = check(admin(app), name)
    assert r.status_code == 422 and "letters only" in r.text
    assert len(app.state.store.list_users()) == 1


@pytest.mark.parametrize("name", ["Maya Rao", "ജിത്തു", "सुनीता", "José-María O'Neil", "Dr. Rao"])
def test_names_in_any_script_are_accepted(app, name):
    assert check(admin(app), name).status_code == 200


def test_a_bad_daily_limit_is_refused(app):
    for limit in ("abc", "0", "-3", "10001", "2.5"):
        assert check(admin(app), "Maya", limit).status_code == 422, limit


def test_the_confirm_window_names_the_person(app):
    page = check(admin(app), "Maya Rao", "50")
    text = " ".join(page.text.split())
    assert "Make an invite for Maya Rao?" in text and "50 turns a day" in text
    assert len(app.state.store.list_users()) == 1  # nothing is made until the confirm


def test_the_invite_screen_has_qr_link_email_and_code_once(app):
    b = admin(app)
    made, _ = make_invite(b, "Maya Rao", "50")
    assert made.status_code == 200
    html = made.text
    code = code_of(html)
    assert "Invite for Maya Rao" in html and "Shown once" in html
    assert 'src="data:image/svg+xml;base64,' in html
    assert f"{SERVER}/join#server=" in html and code in html.replace("%2D", "-")
    assert "Copy link" in html and "Copy email text" in html and "Copy code" in html
    assert "Hi Maya," in html and "expires on" in html and "7 days" in html
    assert 'src="/admin/copy.js"' in html
    assert "script-src 'self'" in made.headers["content-security-policy"]
    # The person exists with the limit, the code works once, and the audit log names the user.
    user = app.state.store.list_users()[-1]
    assert user.display_name == "Maya Rao"
    assert app.state.store.for_user(user.id).daily_limit(200) == 50
    assert [(a, u) for _t, a, u in app.state.store.audit_log() if a == "invite"] == [
        ("invite", user.id)
    ]
    first = TestClient(app).post("/auth/redeem", json={"code": code, "device_name": "Pixel"})
    assert first.status_code == 200
    again = TestClient(app).post("/auth/redeem", json={"code": code, "device_name": "Pixel 2"})
    assert again.status_code in (400, 401, 403, 404)


def test_reloading_or_sending_the_confirm_again_makes_nothing_and_shows_no_code(app):
    b = admin(app)
    page = check(b, "Maya Rao")
    fields = confirm_fields(page.text)
    first = b.post("/admin/people/new/confirm", data=fields)
    code = code_of(first.text)
    second = b.post("/admin/people/new/confirm", data=fields)
    assert "already made" in second.text and code not in second.text
    assert len(app.state.store.list_users()) == 2  # the owner and Maya, not Maya twice
    assert [a for _t, a, _u in app.state.store.audit_log()].count("invite") == 1


def test_the_code_is_not_in_the_audit_log_or_the_page_after_leaving(app):
    b = admin(app)
    made, _ = make_invite(b)
    code = code_of(made.text)
    for path in ("/admin/people", "/admin/people/new", "/admin"):
        assert code not in b.get(path).text
    assert code not in repr(app.state.store.audit_log())


def test_an_invite_stops_working_after_the_invite_days(app):
    b = admin(app)
    made, _ = make_invite(b)
    code = code_of(made.text)
    late = datetime.now(UTC) + timedelta(days=8)
    result = app.state.store.redeem_invite(
        auth.hash_invite_code(auth.normalise_code(code)), "t" * 8, "Pixel", late
    )
    assert result.status == "expired"


def test_without_public_url_only_the_code_is_shown(tmp_path, fakes):
    app = make(tmp_path, fakes, admin_token=ADMIN)
    with TestClient(app):
        made, _ = make_invite(admin(app))
        assert "PUBLIC_URL is not set" in made.text and "data:image/svg" not in made.text
        assert code_of(made.text)


def test_a_name_is_escaped_everywhere(app):
    b = admin(app)
    made, _ = make_invite(b, "José O'Neil")
    assert "José O&#39;Neil" in made.text or "José O'Neil" in made.text
    assert "<script>" not in made.text.split("</main>")[0].replace(
        '<script src="/admin/copy.js">', ""
    )


def test_the_copy_script_is_plain_and_other_pages_still_allow_no_script(app):
    b = admin(app)
    js = b.get("/admin/copy.js")
    assert js.status_code == 200 and js.headers["content-type"].startswith("text/javascript")
    assert "fetch(" not in js.text and "XMLHttpRequest" not in js.text
    assert "script-src" not in b.get("/admin/people").headers["content-security-policy"]
