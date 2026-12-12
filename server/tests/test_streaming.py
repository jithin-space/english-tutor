import asyncio
import json

import pytest

from app.schemas import Correction
from app.streaming import split_sentences, stream_turn
from app.turns import TurnResult

from .conftest import FakeSpeaker

# --- Sentence splitter ---------------------------------------------------------------


@pytest.mark.parametrize(
    ("text", "expected"),
    [
        ("Nice! What did you do?", ["Nice!", "What did you do?"]),
        ("Say hello to Mr. Rao today.", ["Say hello to Mr. Rao today."]),
        ("Use a word, e.g. later, here.", ["Use a word, e.g. later, here."]),
        ("It costs 3.5 rupees. Okay?", ["It costs 3.5 rupees.", "Okay?"]),
        ("Well... let us try. Ready?", ["Well... let us try.", "Ready?"]),
        ("No final punctuation here", ["No final punctuation here"]),
        ("Just one sentence.", ["Just one sentence."]),
        ('He said "go!" Then left.', ['He said "go!"', "Then left."]),
        ("", []),
    ],
)
def test_split_sentences(text, expected):
    assert split_sentences(text) == expected


# --- Endpoint ------------------------------------------------------------------------


def lines(response) -> list[dict]:
    return [json.loads(line) for line in response.text.splitlines() if line]


def stream(client, session_id, **form):
    return client.post(f"/sessions/{session_id}/turns/stream", data=form or {"text": "I go"})


def new_session(client) -> str:
    return client.post("/sessions").json()["session_id"]


def test_stream_sends_turn_then_one_audio_line_per_sentence_then_done(client):
    session_id = new_session(client)
    response = stream(client, session_id)
    assert response.status_code == 200
    assert response.headers["content-type"].startswith("application/x-ndjson")
    got = lines(response)
    assert [line["type"] for line in got] == ["turn", "audio", "audio", "done"]
    assert got[0]["transcript"] == "I go"
    assert got[0]["reply"] == "Nice! What did you talk about with your manager?"
    assert got[0]["corrections"][0]["pattern"] == "past_tense"
    assert [line["index"] for line in got[1:3]] == [0, 1]
    assert all(line["format"] == "mp3" and line["audio_base64"] for line in got[1:3])


def test_stream_saves_the_turn_like_the_plain_endpoint(client):
    session_id = new_session(client)
    stream(client, session_id)
    summary = client.post(f"/sessions/{session_id}/end").json()
    assert summary["errors"][0]["pattern"] == "past_tense"


def test_first_sentence_tts_failure_sends_audio_error_right_after_the_turn(client, fakes):
    fakes[2].fail = True
    got = lines(stream(client, new_session(client)))
    assert [line["type"] for line in got] == ["turn", "audio_error"]


def test_later_sentence_tts_failure_ends_the_stream_with_audio_error(client, fakes):
    class FailsSecond(FakeSpeaker):
        async def speak(self, text: str) -> bytes:
            if text.startswith("What"):
                raise RuntimeError("TTS down")
            return await super().speak(text)

    client.app.state.speaker = FailsSecond()
    got = lines(stream(client, new_session(client)))
    assert [line["type"] for line in got] == ["turn", "audio", "audio_error"]


def test_tutor_failure_is_a_503_not_a_stream(client, fakes):
    from app.tutor import TutorUnavailable

    fakes[1].error = TutorUnavailable("down")
    response = stream(client, new_session(client))
    assert response.status_code == 503
    assert response.headers["content-type"].startswith("application/json")


def test_stream_keeps_the_existing_error_codes(client):
    assert client.post("/sessions/nope/turns/stream", data={"text": "hi"}).status_code == 404
    assert stream(client, new_session(client), text="  ").status_code == 422
    assert (
        client.post(
            "/sessions/x/turns/stream", headers={"Authorization": "Bearer wrong"}
        ).status_code
        == 401
    )


def test_stream_accepts_audio(client):
    from .conftest import make_wav

    response = client.post(
        f"/sessions/{new_session(client)}/turns/stream",
        files={"audio": ("turn.wav", make_wav(), "audio/wav")},
    )
    assert response.status_code == 200
    assert lines(response)[0]["type"] == "turn"


# --- Generator -----------------------------------------------------------------------


def test_generator_stops_speaking_when_the_client_goes_away():
    spoken: list[str] = []

    class Slow:
        audio_format = "mp3"

        async def speak(self, text: str) -> bytes:
            spoken.append(text)
            return b"x"

    result = TurnResult(
        turn_id=1,
        transcript="hi",
        reply="One. Two. Three.",
        corrections=[Correction(original="a", corrected="b", explanation="c", pattern="articles")],
    )

    async def run() -> None:
        gen = stream_turn(result, Slow(), session_id="s", started=0.0, stt_ms=0, tutor_ms=0)
        await anext(gen)  # turn
        await anext(gen)  # audio 0
        await gen.aclose()  # the client disconnected

    asyncio.run(run())
    assert spoken == ["One."]
