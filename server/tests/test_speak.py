"""Reading a line aloud outside a talk (issues 300, 301)."""

import base64
import logging

from app.main import SPEAK_LINES_PER_DAY


def test_a_line_comes_back_as_audio_with_word_times(client, fakes):
    body = client.post("/speak", json={"text": "You did well  today."}).json()
    assert base64.b64decode(body["audio_base64"]) == b"ID3fake-mp3"
    assert body["audio_format"] == "mp3"
    assert [w["word"] for w in body["words"]] == ["You", "did", "well", "today."]
    assert fakes[2].spoken == ["You did well today."]  # spaces tidied


def test_without_word_times_the_list_is_null(client, fakes):
    fakes[2].no_times = True
    assert client.post("/speak", json={"text": "Hello"}).json()["words"] is None


def test_a_down_voice_is_a_503_and_the_text_is_not_logged(client, fakes, caplog):
    caplog.set_level(logging.DEBUG)
    fakes[2].fail = True
    secret = "a very private sentence"
    response = client.post("/speak", json={"text": secret})
    assert response.status_code == 503 and response.json()["code"] == "voice_unavailable"
    assert secret not in caplog.text


def test_empty_and_long_text_are_refused(client):
    assert client.post("/speak", json={"text": "   "}).status_code == 422
    assert client.post("/speak", json={"text": "x" * 701}).status_code == 422


def test_a_person_has_a_daily_limit(client):
    for _ in range(SPEAK_LINES_PER_DAY):
        assert client.post("/speak", json={"text": "Hi"}).status_code == 200
    assert client.post("/speak", json={"text": "Hi"}).json()["code"] == "daily_limit"
