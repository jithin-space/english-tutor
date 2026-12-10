import base64

from .conftest import make_wav


def start(client) -> str:
    response = client.post("/sessions")
    assert response.status_code == 200
    return response.json()["session_id"]


def test_health_needs_no_token(client):
    client.headers.pop("Authorization")
    assert client.get("/health").json() == {"status": "ok"}


def test_rejects_missing_or_wrong_token(client):
    client.headers.pop("Authorization")
    assert client.post("/sessions").status_code == 401
    assert client.post("/sessions", headers={"Authorization": "Bearer nope"}).status_code == 401


def test_start_session_returns_spoken_greeting(client):
    body = client.post("/sessions").json()
    assert body["greeting"]
    assert base64.b64decode(body["audio_base64"]) == b"ID3fake-mp3"


def test_audio_turn_round_trip(client, fakes, tmp_path):
    session_id = start(client)
    response = client.post(
        f"/sessions/{session_id}/turns",
        files={"audio": ("turn.wav", make_wav(), "audio/wav")},
    )
    assert response.status_code == 200
    body = response.json()
    assert body["transcript"] == fakes[0].text
    assert body["reply"].startswith("Nice!")
    assert len(body["corrections"]) == 2  # capped at two
    assert body["audio_format"] == "mp3"
    # Raw audio is kept for later pronunciation analysis.
    assert list((tmp_path / "audio" / session_id).glob("*.wav"))


def test_history_sent_to_tutor_starts_with_learner(client, fakes):
    session_id = start(client)
    client.post(f"/sessions/{session_id}/turns", data={"text": "Hello"})
    client.post(f"/sessions/{session_id}/turns", data={"text": "I am fine"})
    history, _notes = fakes[1].calls[-1]
    roles = [m.role for m in history]
    assert roles[0] == "learner"
    assert roles[-1] == "learner"
    assert all(a != b for a, b in zip(roles, roles[1:], strict=False))  # alternating


def test_rejects_non_wav_and_empty_turns(client):
    session_id = start(client)
    bad = client.post(
        f"/sessions/{session_id}/turns", files={"audio": ("x.mp3", b"ID3...", "audio/mpeg")}
    )
    assert bad.status_code == 415
    assert client.post(f"/sessions/{session_id}/turns").status_code == 422


def test_silence_is_reported(client, fakes):
    fakes[0].text = ""
    session_id = start(client)
    response = client.post(
        f"/sessions/{session_id}/turns", files={"audio": ("t.wav", make_wav(), "audio/wav")}
    )
    assert response.status_code == 422


def test_reply_still_works_when_tts_is_down(client, fakes):
    fakes[2].fail = True
    session_id = start(client)
    body = client.post(f"/sessions/{session_id}/turns", data={"text": "Hi"}).json()
    assert body["reply"] and body["audio_base64"] is None


def test_unknown_session(client):
    assert client.post("/sessions/nope/turns", data={"text": "Hi"}).status_code == 404


def test_end_session_logs_errors_and_feeds_next_session(client, fakes):
    first = start(client)
    client.post(f"/sessions/{first}/turns", data={"text": "I go to office"})
    summary = client.post(f"/sessions/{first}/end").json()
    assert summary["errors"][0]["pattern"] == "past_tense"
    # Ended sessions accept no more turns.
    assert client.post(f"/sessions/{first}/turns", data={"text": "Hi"}).status_code == 409

    second = start(client)
    client.post(f"/sessions/{second}/turns", data={"text": "Hello again"})
    _history, notes = fakes[1].calls[-1]
    assert "past_tense" in notes
    assert "Past tense in stories" in notes
