"""The test that stands between a missing user filter and a leak (ADR 0007, section 2).

It makes two people, A with real data and B with none, and calls every route of the app with
B's token and with A's ids and with ids that never existed. Nothing of A may be readable,
writable or countable. The routes are listed from the app itself: a new route without a case
here fails `test_every_route_has_a_case`, so adding a route forces someone to think about it.
"""

import logging
import uuid
from collections.abc import Callable
from dataclasses import dataclass
from datetime import UTC, datetime

import pytest
from fastapi.testclient import TestClient

from app import auth
from app.config import Settings
from app.db import LearnerFactRow
from app.main import create_app

from .conftest import TOKEN
from .test_accounts import bearer, invite, pair

SECRET = "my secret sentence about Zanzibar"
GHOST = uuid.uuid4().hex  # a session id that never existed


@dataclass
class World:
    app: object
    a: TestClient
    b: TestClient
    anon: TestClient
    session: str  # A's session id
    turn_id: int  # a turn of A's
    feedback_id: int  # A's feedback
    invite_code: str  # an invite A already used


@pytest.fixture
def world(tmp_path, fakes, monkeypatch):
    monkeypatch.setattr(auth, "INVALID_CODE_DELAY", 0)
    transcriber, tutor, speaker = fakes
    settings = Settings(api_token=TOKEN, data_dir=tmp_path, admin_enabled=True)
    app = create_app(settings, transcriber=transcriber, tutor=tutor, speaker=speaker)
    with TestClient(app) as _:
        root = app.state.store
        users = {}
        for name in ("A", "B"):
            uid, code = invite(app, name)
            users[name] = (code, pair(app, code).json()["token"])
        a = TestClient(app, headers=bearer(users["A"][1]))
        b = TestClient(app, headers=bearer(users["B"][1]))
        a.put("/me", json={"goals": SECRET})
        session = a.post("/sessions").json()["session_id"]
        turn = a.post(f"/sessions/{session}/turns", data={"text": SECRET}).json()
        a.post(f"/sessions/{session}/turns", data={"text": "and another one"})
        a.post(f"/sessions/{session}/turns", data={"text": "and a third one"})
        with root._db() as db, db.begin():
            db.add(
                LearnerFactRow(
                    user_id=2, key="job", category="work", fact=SECRET, source_session_id=session
                )
            )
        feedback = a.post(f"/sessions/{session}/feedback", json={"rating": 5, "text": SECRET})
        yield World(
            app,
            a,
            b,
            TestClient(app),
            session,
            turn["turn_id"],
            feedback.json()["id"],
            users["A"][0],
        )
        assert root  # keep the store alive for the whole test


def snapshot(w: World) -> dict:
    """Everything of A's that B must not change, read as A."""
    store = w.app.state.store.for_user(2)
    return {
        "stats": w.a.get("/stats").json(),
        "feedback": w.a.get("/feedback").json(),
        "history": [m.text for m in store.history(w.session)],
        "state": store.session_state(w.session),
        "notes": store.learner_notes(),
        "samples": len(store.metric_samples(__import__("datetime").datetime(2000, 1, 1))),
        "calls": len(store.claude_calls(__import__("datetime").datetime(2000, 1, 1))),
    }


def not_found(response, what: str = "") -> None:
    assert response.status_code == 404, (what, response.status_code, response.text)
    assert SECRET not in response.text


def same_answer(w: World, call: Callable[[str], object]) -> None:
    """A's id and an id that never existed must be answered the same way."""
    mine, ghost = call(w.session), call(GHOST)
    not_found(mine, "A's id")
    not_found(ghost, "ghost id")
    assert mine.json() == ghost.json()


# One case per route, keyed by (METHOD, path template). Each is called with B's token.
CASES: dict[tuple[str, str], Callable[[World], None]] = {}


def case(method: str, path: str):
    def register(fn: Callable[[World], None]):
        CASES[(method, path)] = fn
        return fn

    return register


@case("POST", "/sessions")
def _(w):
    before = w.a.get("/stats").json()["total_sessions"]
    mine = w.b.post("/sessions").json()["session_id"]
    assert mine != w.session
    assert w.a.get("/stats").json()["total_sessions"] == before  # A's count did not change


@case("POST", "/sessions/{session_id}/turns")
def _(w):
    same_answer(w, lambda sid: w.b.post(f"/sessions/{sid}/turns", data={"text": "hello"}))


@case("POST", "/sessions/{session_id}/turns/stream")
def _(w):
    same_answer(w, lambda sid: w.b.post(f"/sessions/{sid}/turns/stream", data={"text": "hello"}))


@case("POST", "/sessions/{session_id}/end")
def _(w):
    same_answer(w, lambda sid: w.b.post(f"/sessions/{sid}/end"))


@case("POST", "/sessions/{session_id}/extend")
def _(w):
    same_answer(w, lambda sid: w.b.post(f"/sessions/{sid}/extend"))


@case("POST", "/sessions/{session_id}/turns/{turn_id}/first-sound")
def _(w):
    same_answer(
        w,
        lambda sid: w.b.post(
            f"/sessions/{sid}/turns/{w.turn_id}/first-sound", json={"first_sound_ms": 5}
        ),
    )


@case("POST", "/sessions/{session_id}/feedback")
def _(w):
    same_answer(
        w, lambda sid: w.b.post(f"/sessions/{sid}/feedback", json={"rating": 1, "text": "x"})
    )


@case("POST", "/feedback")
def _(w):
    assert w.b.post("/feedback", json={"text": "B's own note"}).status_code == 200
    assert [f["text"] for f in w.a.get("/feedback").json()["feedback"]] == [SECRET]


@case("GET", "/feedback")
def _(w):
    for params in ({}, {"unread": "true"}):
        body = w.b.get("/feedback", params=params).json()
        assert body == {"count": 0, "feedback": []}, params


@case("GET", "/me")
def _(w):
    body = w.b.get("/me").json()
    assert body["goals"] is None and SECRET not in str(body)


@case("PUT", "/me")
def _(w):
    assert w.b.put("/me", json={"goals": "B's goal"}).status_code == 200
    assert w.a.get("/me").json()["goals"] != "B's goal"


@case("POST", "/sessions/{session_id}/topic")
def _(w):
    same_answer(w, lambda sid: w.b.post(f"/sessions/{sid}/topic", json={"topic": "x"}))


@case("POST", "/me/welcome")
def _(w):
    assert w.b.post("/me/welcome").status_code == 200
    assert w.a.get("/me").json()["welcomed_at"] is None


@case("DELETE", "/me/consent")
def _(w):
    w.a.post("/me/consent", json={"version": 3, "adult_confirmed": True})
    w.b.post("/me/consent", json={"version": 3, "adult_confirmed": True})
    assert w.b.delete("/me/consent").status_code == 204
    assert w.a.get("/me").json()["consent_version"] == 3
    assert w.b.get("/me").json()["consent_version"] is None


@case("POST", "/me/consent")
def _(w):
    assert w.b.post("/me/consent", json={"version": 3, "adult_confirmed": True}).status_code == 204
    assert w.a.get("/me").json()["consent_version"] is None


@case("GET", "/me/export")
def _(w):
    body = w.b.get("/me/export").json()
    assert SECRET not in str(body) and body["sessions"] == [] and body["learned_facts"] == []


@case("DELETE", "/me")
def _(w):
    assert w.b.delete("/me").status_code == 204
    assert w.a.get("/me/export").json()["sessions"][0]["id"] == w.session


@case("GET", "/me/facts")
def _(w):
    assert w.b.get("/me/facts").json() == []


@case("DELETE", "/me/facts/{key}")
def _(w):
    assert w.b.delete("/me/facts/job").status_code == 404
    assert [f["key"] for f in w.a.get("/me/facts").json()] == ["job"]


@case("POST", "/feedback/mark-read")
def _(w):
    assert w.b.post("/feedback/mark-read").json() == {"marked": 0}
    assert w.b.post("/feedback/mark-read", json={"ids": [w.feedback_id]}).json() == {"marked": 0}
    assert w.a.get("/feedback", params={"unread": "true"}).json()["count"] == 1  # still unread


@case("GET", "/stats")
def _(w):
    stats = w.b.get("/stats").json()
    assert stats["total_sessions"] == 0 and stats["total_learner_words"] == 0
    assert stats["current_streak_days"] == 0 and stats["practice_days_last_30"] == 0
    assert w.a.get("/stats").json()["total_learner_words"] > 0  # A really has data


@case("GET", "/metrics/performance")
def _(w):
    for params in ({}, {"session_id": w.session}, {"user_id": 2}):
        assert w.b.get("/metrics/performance", params=params).status_code == 403


@case("GET", "/metrics/cost")
def _(w):
    for params in ({}, {"session_id": w.session}, {"user_id": 2}):
        assert w.b.get("/metrics/cost", params=params).status_code == 403


@case("POST", "/auth/logout")
def _(w):
    assert w.b.post("/auth/logout").status_code == 204
    assert w.b.get("/stats").status_code == 401
    assert w.a.get("/stats").status_code == 200  # only B's own token ended


@case("POST", "/auth/redeem")
def _(w):
    reused = w.anon.post("/auth/redeem", json={"code": w.invite_code})
    assert reused.status_code == 404 and reused.json()["code"] == "invite_invalid"


@case("GET", "/health")
def _(w):
    assert w.anon.get("/health").json() == {"status": "ok"}


@case("GET", "/situations")
def _(w):  # the pack is the same for everyone and holds nothing of a person
    assert w.a.get("/situations").json() == w.b.get("/situations").json()
    assert w.anon.get("/situations").status_code == 401


@case("GET", "/admin")
def _(w):  # the admin page is not opened by a person's token
    page = w.b.get("/admin", follow_redirects=False)
    assert page.status_code == 303 and SECRET not in page.text


@case("GET", "/admin/people")
def _(w):  # a person's token does not open the People page
    page = w.b.get("/admin/people", follow_redirects=False)
    assert page.status_code == 303 and SECRET not in page.text


@case("GET", "/admin/people/{user_id}")
def _(w):
    page = w.b.get("/admin/people/1", follow_redirects=False)
    assert page.status_code == 303 and SECRET not in page.text


@case("GET", "/admin/weeks")
def _(w):  # a person's token does not open the weekly totals
    page = w.b.get("/admin/weeks", follow_redirects=False)
    assert page.status_code == 303 and SECRET not in page.text


@case("GET", "/admin/weeks.csv")
def _(w):
    page = w.b.get("/admin/weeks.csv", follow_redirects=False)
    assert page.status_code == 303 and SECRET not in page.text


@case("GET", "/admin/login")
def _(w):
    assert SECRET not in w.b.get("/admin/login").text


@case("POST", "/admin/login")
def _(w):  # B's token is not the admin token
    assert (
        w.b.post(
            "/admin/login",
            data={
                "token": "B's token",
            },
            follow_redirects=False,
        ).status_code
        == 401
    )


@case("POST", "/admin/logout")
def _(w):
    assert w.b.post("/admin/logout", follow_redirects=False).status_code == 303


PUBLIC = {
    ("POST", "/auth/redeem"),
    ("GET", "/health"),
    ("GET", "/guide/{key}"),  # fixed public lines of the pages before sign-in
    ("POST", "/guide/consent"),
    ("GET", "/admin"),
    ("GET", "/admin/people"),
    ("GET", "/admin/people/{user_id}"),
    ("GET", "/admin/weeks"),
    ("GET", "/admin/weeks.csv"),
    ("GET", "/admin/login"),
    ("POST", "/admin/login"),
    ("POST", "/admin/logout"),
}


def routes(app) -> set[tuple[str, str]]:
    """Every route, from the app's own OpenAPI description (so routes added through a router
    are listed too)."""
    methods = {"get", "post", "put", "patch", "delete"}
    return {
        (method.upper(), path)
        for path, item in app.openapi()["paths"].items()
        for method in item
        if method in methods
    }


def test_every_route_has_a_case(world):
    listed = routes(world.app)
    assert listed - set(CASES) == set(), "a route has no cross-user case: add one"
    assert set(CASES) - listed == set(), "a case is left for a route that is gone"


@pytest.mark.parametrize("key", sorted(CASES), ids=lambda k: f"{k[0]} {k[1]}")
def test_nothing_of_a_leaks_to_b(world, key):
    before = snapshot(world)
    CASES[key](world)
    assert snapshot(world) == before, "A's data changed or B changed what A sees"


def test_every_protected_route_refuses_a_caller_without_a_token(world):
    for method, path in sorted(routes(world.app) - PUBLIC):
        url = path.replace("{session_id}", world.session).replace("{turn_id}", "1")
        response = world.anon.request(method, url, json={})
        assert response.status_code == 401, (method, path, response.status_code)
        assert response.json()["code"] == "unauthorized"


def test_every_protected_route_refuses_a_revoked_token(world):
    world.b.post("/auth/logout")
    for method, path in sorted(routes(world.app) - PUBLIC):
        url = path.replace("{session_id}", world.session).replace("{turn_id}", "1")
        assert world.b.request(method, url, json={}).status_code == 401, (method, path)


def test_a_full_session_leaves_no_text_or_token_in_the_logs(world, caplog):
    caplog.set_level(logging.DEBUG)
    sid = world.b.post("/sessions").json()["session_id"]
    for text in (SECRET, "another private sentence", "and one more private sentence"):
        world.b.post(f"/sessions/{sid}/turns", data={"text": text})
    world.b.post(f"/sessions/{sid}/end")
    world.b.post(f"/sessions/{sid}/feedback", json={"rating": 4, "text": "private note"})
    for private in (SECRET, "private sentence", "private note", TOKEN):
        assert private not in caplog.text
    tokens = [h for h in world.b.headers.get("authorization", "").split()][-1:]
    assert all(t not in caplog.text for t in tokens)


@case("GET", "/focus")
def _(w):
    assert w.b.get("/focus").json() == {"focus": None}  # B has no talks: nothing of A's shows


@case("GET", "/words/today")
def _(w):
    store_a = w.app.state.store.for_user(1)
    assert store_a.todays_words()  # A has a finished talk, so A has three words
    assert w.b.get("/words/today").json()["words"] == []  # B is new: nothing, and no words of A
    assert [x["word"] for x in w.a.get("/words/today").json()["words"]] == [
        x.word for x, _ in store_a.todays_words()
    ]


@case("GET", "/sessions/{session_id}/summary")
def _(w):
    same_answer(w, lambda sid: w.b.get(f"/sessions/{sid}/summary"))


@case("POST", "/sessions/{session_id}/summary/retry")
def _(w):
    same_answer(w, lambda sid: w.b.post(f"/sessions/{sid}/summary/retry"))


@case("POST", "/speak")
def _(w):
    from app.main import SPEAK_LINES_PER_DAY

    for _i in range(SPEAK_LINES_PER_DAY):
        assert w.b.post("/speak", json={"text": "Hi"}).status_code == 200
    assert w.b.post("/speak", json={"text": "Hi"}).status_code == 429
    assert w.a.post("/speak", json={"text": "Hi"}).status_code == 200  # A's limit is A's own


@case("POST", "/tips/{kind}/dismiss")
def _(w):
    assert w.b.post("/tips/soften_requests/dismiss").status_code == 204
    assert w.app.state.store.for_user(1).next_tone_tip(datetime.now(UTC)) is None
    assert w.b.post("/tips/not_a_tip/dismiss").status_code == 404


@case("POST", "/tips/{kind}/practise")
def _(w):
    assert w.b.post("/tips/soften_requests/practise").status_code == 204
    assert w.b.get("/plan").json()["steps"][0]["kind"] == "tone"
    assert w.a.get("/plan").json()["steps"] == []  # A's plan has no step from B's tap


@case("GET", "/plan")
def _(w):
    store_a = w.app.state.store.for_user(1)
    sid = store_a.create_session()
    store_a.add_turn(sid, "learner", "hello")
    from app.schemas import ErrorPattern, SessionReview

    store_a.end_session(
        sid,
        SessionReview(
            summary="ok",
            strengths=[],
            errors=[ErrorPattern(pattern="articles", example=SECRET, fix="x")],
            focus_next=[SECRET],
            profile_updates=[],
        ),
    )
    assert w.a.get("/plan").json()["focus_skill"] == "Articles"
    body = w.b.get("/plan").json()
    assert body["focus_skill"] is None and body["steps"] == []


@case("GET", "/opening")
def _(w):
    # A has an unfinished activity; B must see only a free chat.
    store_a = w.app.state.store.for_user(1)
    sid = store_a.create_session(topic=SECRET)
    for _i in range(3):
        store_a.add_exchange(
            sid, learner_text="x", audio_path=None, corrections=[], tutor_reply=SECRET
        )
    a_body = w.a.get("/opening").json()
    assert a_body["kind"] == "resume" and a_body["suggestion"]["title"] == SECRET
    b_body = w.b.get("/opening").json()
    assert b_body["kind"] == "free" and b_body["suggestion"] is None
    assert SECRET not in str(b_body)


def _end_a(w):
    from app.schemas import SessionReview

    w.app.state.store.for_user(2).end_session(
        w.session,
        SessionReview(summary="ok", strengths=[], errors=[], focus_next=[], profile_updates=[]),
    )


@case("GET", "/conversations")
def _(w):
    _end_a(w)
    assert [c["id"] for c in w.a.get("/conversations").json()["conversations"]] == [w.session]
    body = w.b.get("/conversations").json()
    assert body == {"conversations": [], "next_before": None}


@case("GET", "/conversations/{session_id}")
def _(w):
    _end_a(w)
    assert w.a.get(f"/conversations/{w.session}").status_code == 200
    same_answer(w, lambda sid: w.b.get(f"/conversations/{sid}"))


@case("DELETE", "/conversations/{session_id}")
def _(w):
    _end_a(w)
    same_answer(w, lambda sid: w.b.delete(f"/conversations/{sid}"))
    assert SECRET in w.a.get(f"/conversations/{w.session}").text  # B changed nothing of A's


def test_nobody_can_continue_a_conversation_of_someone_else(world):
    _end_a(world)
    assert world.a.post("/sessions", json={"continue_session_id": world.session}).status_code == 200
    mine = world.b.post("/sessions", json={"continue_session_id": world.session})
    ghost = world.b.post("/sessions", json={"continue_session_id": GHOST})
    not_found(mine, "A's id")
    assert mine.json() == ghost.json()


@case("GET", "/me/keeps")
def _(w):  # the same words for everyone, nothing of a person
    assert w.a.get("/me/keeps").json() == w.b.get("/me/keeps").json()
    assert w.anon.get("/me/keeps").status_code == 401


@case("POST", "/me/name/speak")
def _(w):  # says only the caller's own saved name
    w.b.put("/me", json={"display_name": "Bela", "name_sound": "Bay-la"})
    assert w.a.post("/me/name/speak").json()["spoken"] != "Bay-la"
    assert w.b.post("/me/name/speak").json()["spoken"] == "Bay-la"


@case("GET", "/guide/{key}")
def _(w):  # fixed public text: the same clip for everyone, signed in or not
    assert w.a.get("/guide/join").content == w.b.get("/guide/join").content
    assert w.anon.get("/guide/join").status_code == 200


@case("POST", "/guide/consent")
def _(w):  # public; the clip depends only on the text sent, never on who asks
    body = {"text": "Your data. We keep ten things."}
    assert (
        w.a.post("/guide/consent", json=body).content
        == w.anon.post("/guide/consent", json=body).content
    )
