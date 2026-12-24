"""The length of each spoken answer is kept as a number (consent notice 3)."""

from app.db import TurnRow

from .test_conversations import make


def test_the_length_of_a_spoken_answer_is_kept_and_the_audio_is_not(tmp_path, fakes):
    from .conftest import make_wav

    app, client = make(tmp_path, fakes)
    with client:
        sid = client.post("/sessions").json()["session_id"]
        spoken = client.post(
            f"/sessions/{sid}/turns", files={"audio": ("a.wav", make_wav(1.5), "audio/wav")}
        )
        assert spoken.status_code == 200
        client.post(f"/sessions/{sid}/turns", data={"text": "typed words here"})
        with app.state.store._db() as db:
            rows = db.query(TurnRow).filter_by(session_id=sid, role="learner").all()
            lengths = [r.answer_ms for r in rows]
            assert [r.audio_path for r in rows] == [None, None]
        assert lengths[0] is not None and 1400 <= lengths[0] <= 1600
        assert lengths[1] is None
        export = client.get("/me/export").json()["sessions"][0]["turns"]
        assert [t["answer_ms"] for t in export if t["role"] == "learner"] == lengths


def test_audio_ms_of_a_broken_file_is_none(tmp_path):
    from app.turns import audio_ms

    bad = tmp_path / "bad.wav"
    bad.write_bytes(b"RIFF")
    assert audio_ms(bad) is None
    assert audio_ms(tmp_path / "missing.ogg") is None
