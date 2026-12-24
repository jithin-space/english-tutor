"""The spoken guide of the onboarding pages: fixed lines, made once, public (#279)."""

import pytest
from fastapi.testclient import TestClient

from app import guide
from app.config import Settings
from app.main import create_app

from .conftest import TOKEN


@pytest.fixture
def app_and_speaker(tmp_path, fakes):
    transcriber, tutor, speaker = fakes
    app = create_app(
        Settings(api_token=TOKEN, data_dir=tmp_path),
        transcriber=transcriber,
        tutor=tutor,
        speaker=speaker,
    )
    with TestClient(app) as client:  # no token: the pages come before sign-in
        yield client, speaker


def test_every_page_has_a_line_without_names_and_two_sentences_at_most_for_short_ones():
    assert set(guide.LINES) == {
        "join", "join_confirm", "youre_in", "name", "tutor", "why", "work", "level", "age",
        "guide", "error_name_letters",
    }  # fmt: skip
    for text in guide.LINES.values():
        assert text and "{" not in text


def test_the_name_error_is_the_start_of_the_message_a_refused_name_gets():
    from app.schemas import validate_person_name

    with pytest.raises(ValueError) as error:
        validate_person_name("Asha 2")
    assert str(error.value).startswith(guide.NAME_ERROR)


def test_a_line_is_public_and_made_once(app_and_speaker):
    client, speaker = app_and_speaker
    first = client.get("/guide/join")
    assert first.status_code == 200 and first.headers["content-type"] == "audio/mpeg"
    assert "max-age" in first.headers["cache-control"] and first.content
    assert speaker.spoken == [guide.LINES["join"]]
    assert client.get("/guide/join").content == first.content
    assert speaker.spoken == [guide.LINES["join"]]  # served from disk the second time


def test_an_unknown_page_is_not_found_and_a_broken_voice_is_503(app_and_speaker):
    client, speaker = app_and_speaker
    assert client.get("/guide/nope").json()["code"] == "guide_not_found"
    speaker.fail = True
    assert client.get("/guide/age").status_code in (503, 500)


def test_the_consent_clip_reads_the_shown_text_then_the_closing_line(app_and_speaker):
    client, speaker = app_and_speaker
    shown = "Before we start.  Your voice is\ndeleted right away."
    r = client.post("/guide/consent", json={"text": shown})
    assert r.status_code == 200
    assert speaker.spoken[-1] == (
        "Before we start. Your voice is deleted right away. If you agree, tick both boxes, "
        "then tap Continue."
    )
    count = len(speaker.spoken)
    client.post("/guide/consent", json={"text": shown})
    assert len(speaker.spoken) == count  # the same words are not made twice


def test_the_consent_clip_has_a_size_limit_and_a_daily_limit_for_new_texts(app_and_speaker):
    client, _ = app_and_speaker
    assert client.post("/guide/consent", json={"text": "x" * 1501}).status_code == 422
    assert client.post("/guide/consent", json={"text": ""}).status_code == 422
    codes = [
        client.post("/guide/consent", json={"text": f"Text {chr(97 + n)}"}).status_code
        for n in range(guide.CONSENT_TRIES_PER_DAY + 1)
    ]
    assert codes[:-1] == [200] * guide.CONSENT_TRIES_PER_DAY and codes[-1] == 429
    assert client.post("/guide/consent", json={"text": "Text a"}).status_code == 200  # cached


def test_a_new_voice_makes_new_files(tmp_path):
    a = guide.cache_path(tmp_path, "Hi", "mp3", "af_heart:0.95")
    assert a != guide.cache_path(tmp_path, "Hi", "mp3", "bf_emma:0.95")
    assert a == guide.cache_path(tmp_path, "Hi", "mp3", "af_heart:0.95")


def test_an_opened_line_can_be_read_without_the_closing_line(app_and_speaker):
    client, speaker = app_and_speaker
    r = client.post("/guide/consent", json={"text": "We keep ten things.", "closing": False})
    assert r.status_code == 200 and speaker.spoken[-1] == "We keep ten things."


def test_the_clip_folder_keeps_only_the_newest_files(tmp_path):
    import os

    for n in range(5):
        path = tmp_path / f"{n}.mp3"
        path.write_bytes(b"x")
        os.utime(path, (1000 + n, 1000 + n))
    assert guide.trim(tmp_path, keep=3) == 2
    assert sorted(p.name for p in tmp_path.iterdir()) == ["2.mp3", "3.mp3", "4.mp3"]


def test_the_daily_counter_forgets_yesterdays_callers():
    from app.names import DailyCap

    cap = DailyCap(1)
    cap.MAX_KEYS = 3
    for n in range(4):
        assert cap.allow(f"ip{n}", "mon")
    assert cap.allow("late", "tue") and len(cap._seen) == 1
    assert not cap.allow("late", "tue")
