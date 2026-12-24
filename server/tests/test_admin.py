import re

import pytest
from fastapi.testclient import TestClient

from app import admin
from app.config import Settings
from app.main import create_app

from .conftest import TOKEN

BAD_TEXT = '<script>alert("x")</script> & <img src=x onerror=alert(1)>'
BEARER = {"Authorization": f"Bearer {TOKEN}"}


@pytest.fixture(autouse=True)
def no_login_delay(monkeypatch):
    monkeypatch.setattr(admin, "WRONG_TOKEN_DELAY", 0)


def make_app(tmp_path, fakes, **settings):
    transcriber, tutor, speaker = fakes
    config = Settings(api_token=TOKEN, data_dir=tmp_path, admin_enabled=True, **settings)
    return create_app(config, transcriber=transcriber, tutor=tutor, speaker=speaker)


@pytest.fixture
def app(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app):  # runs start-up once for the whole test
        yield app


@pytest.fixture
def api(app):
    return TestClient(app, headers=BEARER)


@pytest.fixture
def browser(app):
    return TestClient(app, base_url="http://localhost", follow_redirects=False)


def sign_in(browser):
    response = browser.post("/admin/login", data={"token": TOKEN})
    assert response.status_code == 303
    return response


def test_admin_is_not_there_unless_enabled(tmp_path, fakes):
    transcriber, tutor, speaker = fakes
    config = Settings(api_token=TOKEN, data_dir=tmp_path)
    app = create_app(config, transcriber=transcriber, tutor=tutor, speaker=speaker)
    with TestClient(app, headers=BEARER) as client:
        for path in ("/admin", "/admin/login", "/admin?range=30"):
            assert client.get(path, follow_redirects=False).status_code == 404
        assert client.post("/admin/login", data={"token": TOKEN}).status_code == 404


def test_the_bearer_token_alone_does_not_open_admin(app):
    client = TestClient(app, headers=BEARER, follow_redirects=False)
    response = client.get("/admin")
    assert response.status_code == 303
    assert response.headers["location"] == "/admin/login"


def test_wrong_token_is_refused_without_a_cookie(browser):
    response = browser.post("/admin/login", data={"token": "nope-nope-nope-nope"})
    assert response.status_code == 401
    assert "That token was not accepted." in response.text
    assert "nope-nope" not in response.text
    assert "set-cookie" not in response.headers


def test_login_sets_a_safe_cookie_without_the_token(app):
    browser = TestClient(app, base_url="https://admin.example.org", follow_redirects=False)
    cookie = browser.post("/admin/login", data={"token": TOKEN}).headers["set-cookie"]
    lowered = cookie.lower()
    assert "httponly" in lowered and "secure" in lowered and "samesite=lax" in lowered
    assert "path=/admin" in lowered
    assert "max-age=43200" in lowered
    assert TOKEN not in cookie


def test_the_cookie_is_not_secure_on_localhost_or_when_switched_off(app, tmp_path, fakes):
    local = TestClient(app, base_url="http://localhost", follow_redirects=False)
    assert (
        "secure"
        not in local.post("/admin/login", data={"token": TOKEN}).headers["set-cookie"].lower()
    )
    other = make_app(tmp_path / "x", fakes, admin_cookie_secure=False)
    with TestClient(other, base_url="http://lan.example", follow_redirects=False) as client:
        cookie = client.post("/admin/login", data={"token": TOKEN}).headers["set-cookie"]
    assert "secure" not in cookie.lower()


def test_signed_in_sees_the_dashboard(browser):
    sign_in(browser)
    page = browser.get("/admin")
    assert page.status_code == 200
    assert "Lilibo admin" in page.text
    assert "Sign out" in page.text


def csrf_of(page_text: str) -> str:
    return re.search(r'name="csrf" value="([^"]+)"', page_text).group(1)


def test_sign_out_really_ends_the_session(browser):
    sign_in(browser)
    copied = browser.cookies.get("admin_session", path="/admin")
    token = csrf_of(browser.get("/admin").text)
    assert browser.post("/admin/logout", data={"csrf": token}).status_code == 303
    thief = TestClient(browser.app, base_url="http://localhost", follow_redirects=False)
    thief.cookies.set("admin_session", copied, path="/admin")
    assert thief.get("/admin").status_code == 303


def test_a_forged_or_tampered_cookie_is_refused(browser):
    sign_in(browser)
    good = browser.cookies.get("admin_session", path="/admin")
    for bad in ("garbage", good[:-3] + "abc", "x.9999999999.deadbeef", ""):
        forged = TestClient(browser.app, base_url="http://localhost", follow_redirects=False)
        forged.cookies.set("admin_session", bad, path="/admin")
        assert forged.get("/admin").status_code == 303


def test_an_expired_session_is_refused(app):
    sessions_clock = [1000.0]
    sessions = admin.AdminSessions(TOKEN, clock=lambda: sessions_clock[0])
    cookie = sessions.start()
    assert sessions.valid(cookie)
    sessions_clock[0] += admin.SESSION_HOURS * 3600 + 1
    assert not sessions.valid(cookie)


def test_too_many_failed_logins_refuse_more_wrong_tries(browser):
    for _ in range(admin.FAILED_LOGIN_CAP):
        assert browser.post("/admin/login", data={"token": "wrong-wrong-wrong"}).status_code == 401
    locked = browser.post("/admin/login", data={"token": "wrong-wrong-wrong"})
    assert locked.status_code == 429
    assert "Too many attempts" in locked.text


def test_a_cookie_with_odd_bytes_is_a_redirect_not_a_crash(browser):
    for raw in (b"abc.123.\xe9\xe9", b"\xff\xfe", b"a.b.c.d.\xc3\xa9"):
        response = browser.get("/admin", headers=[(b"cookie", b"admin_session=" + raw)])
        assert response.status_code == 303, raw
    sessions = admin.AdminSessions(TOKEN)
    assert sessions.valid("abc.123.\u00e9\u00e9") is False


def test_the_right_token_still_gets_in_while_locked(browser):
    for _ in range(admin.FAILED_LOGIN_CAP):
        browser.post("/admin/login", data={"token": "wrong-wrong-wrong"})
    assert browser.post("/admin/login", data={"token": "wrong-wrong-wrong"}).status_code == 429
    assert browser.post("/admin/login", data={"token": TOKEN}).status_code == 303


def test_the_failed_login_window_expires():
    now = [0.0]
    sessions = admin.AdminSessions(TOKEN, clock=lambda: now[0])
    for _ in range(admin.FAILED_LOGIN_CAP):
        sessions.failed()
    assert sessions.locked()
    now[0] += admin.FAILED_LOGIN_WINDOW + 1
    assert not sessions.locked()


def test_the_wrong_token_waits_without_blocking(monkeypatch, browser):
    slept = []

    async def fake_sleep(seconds):
        slept.append(seconds)

    monkeypatch.setattr(admin.asyncio, "sleep", fake_sleep)
    monkeypatch.setattr(admin, "WRONG_TOKEN_DELAY", 1.0)
    browser.post("/admin/login", data={"token": "wrong-wrong-wrong"})
    assert 1.0 in slept


def test_failed_logins_never_log_the_attempted_token(browser, caplog):
    caplog.set_level("INFO")
    browser.post("/admin/login", data={"token": "very-secret-attempt"})
    assert "very-secret-attempt" not in caplog.text


def test_every_admin_response_carries_the_security_headers(browser):
    responses = [
        browser.get("/admin"),
        browser.get("/admin/login"),
        browser.post("/admin/login", data={"token": "wrong-wrong-wrong"}),
        sign_in(browser),
        browser.get("/admin"),
        browser.post("/admin/logout"),
    ]
    for response in responses:
        for name, value in admin.SECURITY_HEADERS.items():
            assert response.headers[name] == value, (response.request.url, name)
    csp = responses[0].headers["content-security-policy"]
    assert "default-src 'none'" in csp and "frame-ancestors 'none'" in csp
    assert "script-src" not in csp


def test_empty_data_shows_calm_empty_lines(browser):
    sign_in(browser)
    page = browser.get("/admin").text
    assert "No sessions in this period." in page
    assert "No turns in this period." in page
    assert "No failed turns." in page
    assert "No Claude calls in this period." in page
    assert "No feedback yet." in page
    assert "Could not load" not in page


def test_feedback_text_and_details_are_escaped(api, browser):
    sid = api.post("/sessions").json()["session_id"]
    api.post(
        f"/sessions/{sid}/feedback",
        json={
            "rating": 4,
            "text": BAD_TEXT,
            "kind": "bug",
            "app_version": "<b>1</b>",
            "device_model": "<i>Pixel</i>",
            "network": "<u>wifi</u>",
        },
    )
    sign_in(browser)
    page = browser.get("/admin").text
    for raw in ("<script>", "<img src=x", "<b>1</b>", "<i>Pixel</i>", "<u>wifi</u>"):
        assert raw not in page
    assert "&lt;script&gt;" in page and "&lt;i&gt;Pixel&lt;/i&gt;" in page
    assert "4 of 5" in page and "Bug" in page


def test_long_feedback_is_cut(api, browser):
    api.post("/feedback", json={"text": "w" * 900, "kind": "idea"})
    sign_in(browser)
    page = browser.get("/admin").text
    assert "w" * 600 + "…" in page and "w" * 601 not in page


def test_real_sessions_show_up_without_any_conversation_text(api, browser):
    sid = api.post("/sessions").json()["session_id"]
    for text in ("my secret sentence one", "my secret sentence two", "my secret sentence three"):
        api.post(f"/sessions/{sid}/turns", data={"text": text})
    sign_in(browser)
    page = browser.get("/admin").text
    assert "secret sentence" not in page
    assert "1</b><span>Sessions" in page
    assert "Whole turn" in page and "Claude" in page
    assert "No failed turns." in page


def test_a_failed_turn_is_listed_with_its_stage(api, browser, fakes):
    transcriber, _, _ = fakes
    sid = api.post("/sessions").json()["session_id"]
    transcriber.fail = True
    api.post(f"/sessions/{sid}/turns", files={"audio": ("a.wav", b"RIFF", "audio/wav")})
    sign_in(browser)
    page = browser.get("/admin").text
    assert "1 of 1 turns failed (100.0%)" in page
    assert "speech to text" in page
    assert '<th scope="row">' in page


def test_cost_needs_prices_and_shows_dollars_with_them(tmp_path, fakes):
    app = make_app(
        tmp_path,
        fakes,
        claude_price_input=2.0,
        claude_price_cache_read=0.1,
        claude_price_cache_write=2.5,
        claude_price_output=10.0,
    )
    with TestClient(app, headers=BEARER) as api:
        sid = api.post("/sessions").json()["session_id"]
        api.post(f"/sessions/{sid}/turns", data={"text": "hello"})
        browser = TestClient(app, base_url="http://localhost", follow_redirects=False)
        sign_in(browser)
        page = browser.get("/admin").text
    assert "Cost this period" in page and "$0.0" in page


def test_cost_without_prices_shows_tokens_and_dashes(api, browser):
    sid = api.post("/sessions").json()["session_id"]
    api.post(f"/sessions/{sid}/turns", data={"text": "hello"})
    sign_in(browser)
    page = browser.get("/admin").text
    assert "Input tokens" in page and "—" in page


def test_range_switch_and_bad_values(browser):
    sign_in(browser)
    seven = browser.get("/admin?range=7").text
    thirty = browser.get("/admin?range=30").text
    assert 'aria-current="page"' in seven and "30 days" in seven
    assert thirty.count('aria-current="page"') == 1
    assert browser.get("/admin?range=999").status_code == 200
    for odd in ("abc", "1&more=x", "-5"):
        response = browser.get(f"/admin?range={odd}")
        assert response.status_code == 200
        assert response.headers["content-security-policy"]
    assert browser.get("/admin?range=30&more=abc").status_code == 200


def test_one_failing_section_does_not_break_the_page(api, browser, app, monkeypatch):
    api.post("/feedback", json={"text": "still here"})
    monkeypatch.setattr(app.state.store, "admin_metric_samples", lambda *a, **k: 1 / 0)
    sign_in(browser)
    page = browser.get("/admin")
    assert page.status_code == 200
    assert page.text.count("Could not load this section.") == 2  # speed and failed turns
    assert "still here" in page.text
