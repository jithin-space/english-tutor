"""Body limits, the token check before the body, and the address behind a proxy."""

import asyncio

import pytest
from fastapi.testclient import TestClient

from app import auth
from app.limits import (
    MAX_AUDIO_BYTES,
    SMALL_LIMIT,
    UPLOAD_LIMIT,
    client_ip,
    parse_networks,
)

from .conftest import TOKEN, make_wav
from .test_accounts import bearer, invite, make_app, signed_in

TRUSTED = parse_networks("127.0.0.0/8,::1/128,172.16.0.0/12")


def run_asgi(app, path, chunks, headers, method="POST"):
    """Calls the app directly with a body that arrives in `chunks`, and reports the status and
    how many chunks the app asked for. A real server would stop sending when the app stops."""
    pulled = 0
    sent: list[dict] = []
    pending = list(chunks)

    async def receive():
        nonlocal pulled
        pulled += 1
        if pending:
            return {"type": "http.request", "body": pending.pop(0), "more_body": bool(pending)}
        return {"type": "http.request", "body": b"", "more_body": False}

    async def send(message):
        sent.append(message)

    scope = {
        "type": "http",
        "asgi": {"version": "3.0"},
        "http_version": "1.1",
        "method": method,
        "path": path,
        "raw_path": path.encode(),
        "query_string": b"",
        "root_path": "",
        "scheme": "http",
        "headers": [(k.lower().encode(), v.encode()) for k, v in headers.items()],
        "client": ("203.0.113.9", 50000),
        "server": ("test", 80),
        "app": app,
        "state": {},
    }
    asyncio.run(app(scope, receive, send))
    start = next(m for m in sent if m["type"] == "http.response.start")
    return start["status"], pulled


@pytest.fixture
def server(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app):
        yield app


PART_START = (
    b'--b\r\nContent-Disposition: form-data; name="audio"; filename="t.wav"\r\n'
    b"Content-Type: audio/wav\r\n\r\n"
)


def session_for_owner(server):
    owner = TestClient(server, headers=bearer(TOKEN))
    return owner, owner.post("/sessions").json()["session_id"]


# --- Token first ----------------------------------------------------------------------


def test_a_stranger_cannot_make_the_server_read_a_big_upload(server):
    status, pulled = run_asgi(
        server,
        "/sessions/x/turns",
        [b"x" * 1024] * 50,
        {"content-type": "multipart/form-data; boundary=b", "content-length": "51200"},
    )
    assert status == 401 and pulled == 0  # not one chunk of the body was read


@pytest.mark.parametrize(
    "auth_header", [{}, {"authorization": "Bearer nope"}, {"authorization": "x"}]
)
def test_every_route_with_a_body_refuses_without_a_good_token(server, auth_header):
    for method, path in (
        ("POST", "/sessions/x/turns/stream"),
        ("PUT", "/me"),
        ("POST", "/feedback"),
        ("POST", "/me/consent"),
    ):
        status, pulled = run_asgi(
            server, path, [b"{}"], {"content-length": "2", **auth_header}, method=method
        )
        assert status == 401 and pulled == 0, (method, path)


def test_a_switched_off_person_is_refused_before_the_body(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app):
        uid, _, token = signed_in(app, "Asha")
        app.state.store.set_disabled(uid, True)
        status, pulled = run_asgi(
            app, "/sessions/x/turns", [b"x"], {"content-length": "1", **bearer_lower(token)}
        )
        assert status == 401 and pulled == 0


def bearer_lower(token):
    return {"authorization": f"Bearer {token}"}


def test_a_good_token_still_gets_through_and_a_normal_recording_works(server):
    owner, sid = session_for_owner(server)
    response = owner.post(
        f"/sessions/{sid}/turns", files={"audio": ("t.wav", make_wav(), "audio/wav")}
    )
    assert response.status_code == 200


# --- Size -----------------------------------------------------------------------------


def test_a_declared_size_over_the_limit_is_refused_at_once(server):
    status, pulled = run_asgi(
        server,
        "/sessions/x/turns",
        [b"x"],
        {"content-length": str(UPLOAD_LIMIT + 1), **bearer_lower(TOKEN)},
    )
    assert status == 413 and pulled == 0


def test_the_upload_error_keeps_the_code_the_app_already_knows(server):
    owner, sid = session_for_owner(server)
    big = b"\0" * (MAX_AUDIO_BYTES + 200_000)
    response = owner.post(f"/sessions/{sid}/turns", files={"audio": ("t.wav", big, "audio/wav")})
    assert response.status_code == 413 and response.json()["code"] == "audio_too_long"


def test_a_body_with_no_content_length_is_stopped_while_it_streams_in(server):
    chunks = [PART_START] + [b"x" * (1024 * 1024)] * 100
    status, pulled = run_asgi(
        server,
        "/sessions/x/turns",
        chunks,
        {"content-type": "multipart/form-data; boundary=b", **bearer_lower(TOKEN)},
    )
    assert status == 413
    assert pulled <= 25  # about 20 MB was read, never the 100 MB that was offered


def test_a_wrong_content_length_does_not_get_round_the_limit(server):
    chunks = [PART_START] + [b"x" * (1024 * 1024)] * 40
    status, pulled = run_asgi(
        server,
        "/sessions/x/turns",
        chunks,
        {
            "content-length": "1000",
            "content-type": "multipart/form-data; boundary=b",
            **bearer_lower(TOKEN),
        },
    )
    assert status == 413 and pulled <= 25


def test_text_routes_have_a_small_limit(server):
    owner = TestClient(server, headers=bearer(TOKEN))
    response = owner.put("/me", json={"goals": "x" * (SMALL_LIMIT + 10)})
    assert response.status_code == 413 and response.json()["code"] == "request_too_large"


def test_the_public_invite_route_takes_only_a_tiny_body(server):
    response = TestClient(server).post("/auth/redeem", json={"code": "A" * 20_000})
    assert response.status_code == 413


# --- The address behind a proxy -------------------------------------------------------


def test_forwarded_address_is_believed_only_from_a_trusted_proxy():
    assert client_ip("172.18.0.2", "198.51.100.7", TRUSTED) == "198.51.100.7"
    assert client_ip("127.0.0.1", "198.51.100.7, 172.18.0.5", TRUSTED) == "198.51.100.7"
    # A caller who sends their own header is not believed: only the proxy's right-hand entry is.
    assert client_ip("172.18.0.2", "10.9.9.9, 198.51.100.7", TRUSTED) == "198.51.100.7"
    # Not from a trusted proxy: the header is ignored.
    assert client_ip("203.0.113.9", "198.51.100.7", TRUSTED) == "203.0.113.9"
    assert client_ip("172.18.0.2", None, TRUSTED) == "172.18.0.2"
    assert client_ip(None, "198.51.100.7", TRUSTED) == "unknown"
    assert client_ip("172.18.0.2", "not-an-address", TRUSTED) == "172.18.0.2"


def test_wrong_codes_are_counted_per_visitor_behind_a_trusted_proxy(tmp_path, fakes, monkeypatch):
    monkeypatch.setattr(auth, "INVALID_CODE_DELAY", 0)
    app = make_app(tmp_path, fakes)
    with TestClient(app):
        proxy = TestClient(app, client=("127.0.0.1", 40000))

        def wrong(visitor):
            return proxy.post(
                "/auth/redeem",
                json={"code": "WRONG-CODE"},
                headers={"x-forwarded-for": visitor},
            )

        for _ in range(auth.REDEEM_FAILURES_PER_IP):
            assert wrong("198.51.100.1").status_code == 404
        assert wrong("198.51.100.1").status_code == 429  # this visitor is slowed down
        assert wrong("198.51.100.2").status_code == 404  # others behind the proxy are not
        # A right code is never blocked.
        _, code = invite(app, "Ben")
        ok = proxy.post(
            "/auth/redeem", json={"code": code}, headers={"x-forwarded-for": "198.51.100.1"}
        )
        assert ok.status_code == 200


def test_the_global_cap_still_holds_when_visitors_keep_changing_address(
    tmp_path, fakes, monkeypatch
):
    monkeypatch.setattr(auth, "INVALID_CODE_DELAY", 0)
    app = make_app(tmp_path, fakes)
    with TestClient(app):
        proxy = TestClient(app, client=("127.0.0.1", 40000))
        for number in range(auth.REDEEM_FAILURES_GLOBAL):
            r = proxy.post(
                "/auth/redeem",
                json={"code": "WRONG-CODE"},
                headers={"x-forwarded-for": f"198.51.{number // 250}.{number % 250 + 1}"},
            )
            assert r.status_code == 404
        r = proxy.post(
            "/auth/redeem",
            json={"code": "WRONG-CODE"},
            headers={"x-forwarded-for": "192.0.2.77"},
        )
        assert r.status_code == 429


def test_an_untrusted_peer_cannot_dodge_the_cap_with_a_made_up_header(tmp_path, fakes, monkeypatch):
    monkeypatch.setattr(auth, "INVALID_CODE_DELAY", 0)
    app = make_app(tmp_path, fakes)
    with TestClient(app):
        stranger = TestClient(app, client=("203.0.113.9", 40000))
        for number in range(auth.REDEEM_FAILURES_PER_IP):
            stranger.post(
                "/auth/redeem",
                json={"code": "WRONG-CODE"},
                headers={"x-forwarded-for": f"198.51.100.{number}"},
            )
        r = stranger.post(
            "/auth/redeem",
            json={"code": "WRONG-CODE"},
            headers={"x-forwarded-for": "198.51.100.200"},
        )
        assert r.status_code == 429
