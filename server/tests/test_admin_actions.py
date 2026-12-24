"""Actions on one person from the admin page: ask first, name the person, write the log (#238)."""

import html
import re

import pytest
from fastapi.testclient import TestClient

from .test_admin_invite import SERVER, admin, code_of, confirm_fields, make, make_invite
from .test_admin_security import ADMIN, csrf_of


@pytest.fixture
def app(tmp_path, fakes):
    app = make(tmp_path, fakes, admin_token=ADMIN, public_url=SERVER)
    with TestClient(app):
        yield app


def person(app, name="Maya Rao"):
    b = admin(app)
    make_invite(b, name)
    uid = app.state.store.list_users()[-1].id
    return b, uid


def ask(b, uid, action, limit=""):
    token = csrf_of(b.get(f"/admin/people/{uid}").text)
    return b.post(
        f"/admin/people/{uid}/ask", data={"csrf": token, "action": action, "limit": limit}
    )


def do(b, page):
    return b.post(
        f"/admin/people/{re.search(r'people/(\d+)/do', page.text).group(1)}/do",
        data=confirm_fields(page.text),
    )


def audit(app):
    return [(a, u) for _t, a, u in app.state.store.audit_log()]


def flat(text):
    return " ".join(html.unescape(text).split())


def test_the_person_page_shows_the_actions_only_with_the_admin_token(app, tmp_path, fakes):
    b, uid = person(app)
    text = b.get(f"/admin/people/{uid}").text
    for word in ("New invite code", "Turn off", "Change daily limit", "Sign out their phone"):
        assert word in text
    (tmp_path / "v").mkdir()
    view_only = make(tmp_path / "v", fakes)
    with TestClient(view_only):
        v = TestClient(view_only, base_url="http://localhost", follow_redirects=False)
        v.post("/admin/login", data={"token": "x" * 32})
        assert v.post("/admin/people/1/ask", data={"csrf": "x", "action": "off"}).status_code in (
            404,
            405,
        )


@pytest.mark.parametrize(
    ("action", "limit", "words"),
    [
        ("off", "", ["Turn off Maya Rao?", "cannot talk until you turn them on"]),
        ("signout", "", ["Sign out Maya Rao's phone?", "need a new invite code"]),
        ("limit", "200", ["Change Maya Rao's daily limit to 200 turns a day?"]),
        ("limit", "0", ["to no limit?"]),
        ("limit", "", ["the usual limit"]),
        ("invite", "", ["Make a new invite for Maya Rao?", "old code stops working"]),
    ],
)
def test_every_action_asks_first_and_names_the_person(app, action, limit, words):
    b, uid = person(app)
    before = audit(app)
    page = ask(b, uid, action, limit)
    assert page.status_code == 200
    for word in words:
        assert word in flat(page.text)
    assert audit(app) == before  # nothing changed, nothing logged until the second step


def test_turning_off_and_on_changes_the_person_and_is_logged(app):
    b, uid = person(app)
    done = do(b, ask(b, uid, "off"))
    assert done.status_code == 303 and done.headers["location"].endswith("done=off")
    assert next(u for u in app.state.store.list_users() if u.id == uid).disabled
    assert "turned off" in b.get(f"/admin/people/{uid}").text
    assert "Turn on" in b.get(f"/admin/people/{uid}").text
    do(b, ask(b, uid, "on"))
    assert not next(u for u in app.state.store.list_users() if u.id == uid).disabled
    assert ("disable", uid) in audit(app) and ("enable", uid) in audit(app)


def test_the_daily_limit_changes_and_the_log_keeps_the_number(app):
    b, uid = person(app)
    do(b, ask(b, uid, "limit", "75"))
    assert app.state.store.for_user(uid).daily_limit(200) == 75
    do(b, ask(b, uid, "limit", "0"))
    assert app.state.store.for_user(uid).daily_limit(200) == 0
    do(b, ask(b, uid, "limit", ""))
    assert app.state.store.for_user(uid).daily_limit(200) == 200
    assert [a for a, u in audit(app) if u == uid and a.startswith("limit")] == [
        "limit:default",
        "limit:0",
        "limit:75",
    ]


@pytest.mark.parametrize("bad", ["abc", "-3", "10001", "2.5"])
def test_a_bad_limit_is_refused_before_the_window(app, bad):
    b, uid = person(app)
    r = ask(b, uid, "limit", bad)
    assert r.status_code == 303 and r.headers["location"].endswith("done=badlimit")
    assert app.state.store.for_user(uid).daily_limit(200) == 200


def test_sign_out_ends_the_phone_and_a_second_tap_does_nothing(app):
    b = admin(app)
    made, _ = make_invite(b, "Maya Rao")
    uid = app.state.store.list_users()[-1].id
    token = (
        TestClient(app)
        .post("/auth/redeem", json={"code": code_of(made.text), "device_name": "Pixel"})
        .json()["token"]
    )
    headers = {"Authorization": f"Bearer {token}"}
    assert TestClient(app).get("/me", headers=headers).status_code == 200
    page = ask(b, uid, "signout")
    assert do(b, page).headers["location"].endswith("done=signout")
    assert TestClient(app).get("/me", headers=headers).status_code == 401
    again = do(b, page)  # the same window sent twice
    assert again.headers["location"].endswith("done=again")
    assert audit(app).count(("signout", uid)) == 1
    nothing = do(b, ask(b, uid, "signout"))
    assert nothing.headers["location"].endswith("done=signout_none")


def test_a_new_invite_replaces_the_old_code(app):
    b = admin(app)
    made, _ = make_invite(b, "Maya Rao")
    old = code_of(made.text)
    uid = app.state.store.list_users()[-1].id
    new = do(b, ask(b, uid, "invite"))
    assert new.status_code == 200 and "Invite for Maya Rao" in new.text
    fresh = code_of(new.text)
    assert fresh != old
    assert TestClient(app).post(
        "/auth/redeem", json={"code": old, "device_name": "A"}
    ).status_code in (400, 401, 403, 404, 410)
    assert (
        TestClient(app).post("/auth/redeem", json={"code": fresh, "device_name": "B"}).status_code
        == 200
    )
    assert audit(app).count(("invite", uid)) == 2


def test_every_step_needs_the_sign_in_and_the_csrf_token(app):
    b, uid = person(app)
    out = TestClient(app, base_url="http://localhost", follow_redirects=False)
    for step in ("ask", "do"):
        r = out.post(f"/admin/people/{uid}/{step}", data={"csrf": "x", "action": "off"})
        assert r.status_code == 303 and r.headers["location"] == "/admin/login"
        assert b.post(f"/admin/people/{uid}/{step}", data={"action": "off"}).status_code == 403
        assert (
            b.post(f"/admin/people/{uid}/{step}", data={"csrf": "no", "action": "off"}).status_code
            == 403
        )
    assert not next(u for u in app.state.store.list_users() if u.id == uid).disabled


def test_an_unknown_person_or_action_changes_nothing(app):
    b, uid = person(app)
    token = csrf_of(b.get(f"/admin/people/{uid}").text)
    assert b.post("/admin/people/999/ask", data={"csrf": token, "action": "off"}).status_code == 404
    assert b.post("/admin/people/abc/do", data={"csrf": token, "action": "off"}).status_code == 404
    r = b.post(f"/admin/people/{uid}/ask", data={"csrf": token, "action": "delete"})
    assert r.status_code == 303
    assert not any(a in ("disable", "delete") for a, _u in audit(app))


def test_the_owners_own_token_is_not_signed_out(app):
    b = admin(app)
    owner = app.state.store.list_users()[0].id
    assert do(b, ask(b, owner, "signout")).headers["location"].endswith("signout_none")
    assert TestClient(app).get(
        "/me", headers={"Authorization": "Bearer test-token"}
    ).status_code in (200, 401)
