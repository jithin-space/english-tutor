"""Word times with each spoken sentence (issues 290 and 287): one source, never a failure."""

import base64
import json

import httpx
import pytest

from app.tts import KokoroSpeaker, WordTime, words_from_timestamps

from .test_streaming import early, lines, new_session


def stamps(*items):
    return [{"word": w, "start_time": s, "end_time": e} for w, s, e in items]


def test_words_join_their_punctuation_and_become_milliseconds():
    got = words_from_timestamps(
        "Hello, this is it.",
        stamps(
            ("Hello", 0.02, 0.52),
            (",", 0.52, 0.52),
            ("this", 0.6, 0.9),
            ("is", 0.9, 1.0),
            ("it", 1.0, 1.3),
            (".", 1.3, 1.3),
        ),
    )
    assert got == [
        WordTime("Hello,", 20, 520),
        WordTime("this", 600, 900),
        WordTime("is", 900, 1000),
        WordTime("it.", 1000, 1300),
    ]


def test_times_that_do_not_line_up_with_the_text_are_dropped():
    assert words_from_timestamps("one two three", stamps(("one", 0, 1), ("two", 1, 2))) is None


def kokoro(handler):
    speaker = KokoroSpeaker("http://kokoro", "af", 1.0)
    speaker._client = httpx.AsyncClient(
        transport=httpx.MockTransport(handler), base_url="http://kokoro"
    )
    return speaker


@pytest.mark.anyio
async def test_kokoro_gives_audio_and_times_from_the_captioned_route():
    seen = []

    def handler(request):
        seen.append(request.url.path)
        body = {
            "audio": base64.b64encode(b"MP3").decode(),
            "audio_format": "mp3",
            "timestamps": stamps(("Hi", 0.0, 0.3), ("there", 0.3, 0.7)),
        }
        return httpx.Response(200, json=body)

    spoken = await kokoro(handler).speak_timed("Hi there")
    assert spoken.audio == b"MP3" and spoken.words == [
        WordTime("Hi", 0, 300),
        WordTime("there", 300, 700),
    ]
    assert seen == ["/dev/captioned_speech"]


@pytest.mark.anyio
async def test_a_failing_captioned_route_falls_back_to_plain_speech():
    seen = []

    def handler(request):
        seen.append(request.url.path)
        if request.url.path == "/dev/captioned_speech":
            return httpx.Response(500, text="boom")
        return httpx.Response(200, content=b"PLAIN")

    speaker = kokoro(handler)
    spoken = await speaker.speak_timed("Hi there")
    assert spoken.audio == b"PLAIN" and spoken.words is None
    assert seen == ["/dev/captioned_speech", "/v1/audio/speech"]


@pytest.mark.anyio
async def test_a_kokoro_without_the_route_is_asked_only_once():
    seen = []

    def handler(request):
        seen.append(request.url.path)
        if request.url.path == "/dev/captioned_speech":
            return httpx.Response(404)
        return httpx.Response(200, content=b"PLAIN")

    speaker = kokoro(handler)
    await speaker.speak_timed("One")
    await speaker.speak_timed("Two")
    assert seen == ["/dev/captioned_speech", "/v1/audio/speech", "/v1/audio/speech"]


@pytest.mark.anyio
async def test_a_sick_timed_route_rests_after_three_failures_in_a_row_and_comes_back(monkeypatch):
    seen = []
    sick = [True]

    def handler(request):
        seen.append(request.url.path)
        if request.url.path == "/dev/captioned_speech":
            if sick[0]:
                return httpx.Response(503, text="busy")
            body = {
                "audio": base64.b64encode(b"MP3").decode(),
                "audio_format": "mp3",
                "timestamps": stamps(("Hi", 0.0, 0.3)),
            }
            return httpx.Response(200, json=body)
        return httpx.Response(200, content=b"PLAIN")

    clock = [1000.0]
    monkeypatch.setattr("app.tts.time.monotonic", lambda: clock[0])
    speaker = kokoro(handler)
    for _ in range(3):
        await speaker.speak_timed("Hi")
    seen.clear()
    spoken = await speaker.speak_timed("Hi")  # resting: plain speech only, no second request
    assert spoken.audio == b"PLAIN" and seen == ["/v1/audio/speech"]
    clock[0] += 301
    sick[0] = False
    spoken = await speaker.speak_timed("Hi")  # rested: the timed route is tried again
    assert spoken.words == [WordTime("Hi", 0, 300)]


@pytest.mark.anyio
async def test_a_good_answer_resets_the_count_and_odd_times_do_not_count(monkeypatch):
    answers = iter([500, 200, 500, 500, 200])

    def handler(request):
        if request.url.path != "/dev/captioned_speech":
            return httpx.Response(200, content=b"PLAIN")
        code = next(answers)
        if code == 500:
            return httpx.Response(500)
        body = {
            "audio": base64.b64encode(b"MP3").decode(),
            "audio_format": "mp3",
            "timestamps": stamps(("Hi", 0.0, 0.3)),
        }
        return httpx.Response(200, json=body)

    speaker = kokoro(handler)
    for _ in range(5):
        await speaker.speak_timed("Hi")
    assert speaker._timed_rest_until == 0.0  # never three in a row
    assert speaker._timed_failures == 0


def test_each_streamed_sentence_carries_its_word_times(client):
    session_id = new_session(client)
    got = [line for line in lines(early(client, session_id)) if line["type"] == "audio"]
    assert [line["text"] for line in got] == ["Nice!", "What did you talk about with your manager?"]
    first = got[0]["words"]
    assert first == [{"word": "Nice!", "start_ms": 0, "end_ms": 90}]
    second = got[1]["words"]
    assert [w["word"] for w in second] == "What did you talk about with your manager?".split()
    assert second[1]["start_ms"] == 100 and json.dumps(second)  # the fake: 100 ms a word


def test_without_times_the_audio_line_has_no_words_field(client, fakes):
    fakes[2].no_times = True
    session_id = new_session(client)
    got = [line for line in lines(early(client, session_id)) if line["type"] == "audio"]
    assert got and all("words" not in line for line in got)
    assert all(line["audio_base64"] for line in got)
