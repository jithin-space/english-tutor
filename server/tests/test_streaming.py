import asyncio
import json
import logging
from datetime import datetime

import pytest

from app.schemas import Correction
from app.streaming import split_sentences, stream_turn
from app.turns import TurnResult
from app.tutor import TutorUnavailable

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


# --- Phase 2: speak while the tutor is still writing (?early=true) ---------------------


def early(client, session_id, **form):
    return client.post(
        f"/sessions/{session_id}/turns/stream?early=true", data=form or {"text": "I go"}
    )


def test_early_turn_logs_where_the_first_sound_waited_without_learner_text(client, caplog):
    session_id = new_session(client)
    with caplog.at_level(logging.INFO, logger="english_tutor"):
        early(client, session_id, text="I go to office")
    [line] = [r.getMessage() for r in caplog.records if r.getMessage().startswith("turn_timing")]
    for part in ("first_audio_ms=", "first_sentence_ms=", "first_sentence_tts_ms="):
        assert part in line
    assert "first_sentence_words=1" in line  # the fake tutor's first sentence is "Nice!"
    assert "office" not in line


def test_early_stream_speaks_before_the_tutor_has_finished(client, fakes):
    _, tutor, speaker = fakes
    speaker.log = tutor.events
    session_id = new_session(client)
    response = early(client, session_id)
    assert response.status_code == 200
    got = lines(response)
    assert [line["type"] for line in got] == ["audio", "audio", "turn", "done"]
    assert [line["text"] for line in got[:2]] == [
        "Nice!",
        "What did you talk about with your manager?",
    ]
    assert [line["index"] for line in got[:2]] == [0, 1]
    # The first sentence was spoken while the corrections were still being written.
    assert tutor.events.index("spoke:Nice!") < tutor.events.index("turn_written")
    turn = got[2]
    assert turn["reply"] == "Nice! What did you talk about with your manager?"
    assert len(turn["corrections"]) == 2  # the strictness limit still applies


def test_early_stream_saves_the_turn_once_and_counts_it(client, fakes):
    session_id = new_session(client)
    result = lines(early(client, session_id))[-2]
    again = client.post(f"/sessions/{session_id}/turns", data={"text": "More"})
    assert again.json()["turn_id"] > result["turn_id"]
    rows = client.app.state.store.for_user(1).metric_samples(datetime(2000, 1, 1))
    assert len(rows) == 2  # one metric for each turn, none doubled
    streamed, plain = sorted(rows, key=lambda r: r.created_at)
    assert streamed.first_audio_ms is not None and plain.first_audio_ms is None
    assert streamed.output_tokens == 35  # the tutor's tokens were counted


def test_early_stream_tutor_failure_before_any_sound_is_an_http_error(client, fakes):
    _, tutor, _ = fakes
    tutor.error = TutorUnavailable("Claude API error: APIConnectionError")
    session_id = new_session(client)
    response = early(client, session_id)
    assert response.status_code == 503
    assert response.json()["code"] == "tutor_unavailable"
    tutor.error = None
    assert early(client, session_id).status_code == 200  # nothing was saved: a retry works


def test_early_stream_tutor_failure_after_the_first_sentence_ends_with_an_error_line(client, fakes):
    _, tutor, _ = fakes
    tutor.fail_after_reply = True
    session_id = new_session(client)
    got = lines(early(client, session_id))
    assert got[-1] == {"type": "error", "code": "tutor_unavailable"}
    assert "done" not in [line["type"] for line in got]
    tutor.fail_after_reply = False
    retry = lines(early(client, session_id))
    assert retry[-1]["type"] == "done" and retry[-2]["type"] == "turn"  # no turn was saved


def test_early_stream_speech_failure_keeps_the_text(client, fakes):
    _, _, speaker = fakes
    speaker.fail = True
    session_id = new_session(client)
    got = lines(early(client, session_id))
    types = [line["type"] for line in got]
    assert types.count("audio_error") == 1 and "audio" not in types
    assert types[-2:] == ["turn", "done"]


def test_early_stream_retry_with_the_same_key_serves_the_saved_turn(client, fakes):
    _, tutor, _ = fakes
    session_id = new_session(client)
    headers = {"Idempotency-Key": "early-key-0001"}
    first = client.post(
        f"/sessions/{session_id}/turns/stream?early=true", data={"text": "I go"}, headers=headers
    )
    second = client.post(
        f"/sessions/{session_id}/turns/stream?early=true", data={"text": "I go"}, headers=headers
    )
    turn_id = [line for line in lines(first) if line["type"] == "turn"][0]["turn_id"]
    again = lines(second)
    assert again[0]["type"] == "turn" and again[0]["turn_id"] == turn_id  # usual order
    assert len(tutor.calls) == 1  # the tutor was asked once


def test_the_default_stream_order_is_unchanged(client):
    got = lines(stream(client, new_session(client)))
    assert [line["type"] for line in got] == ["turn", "audio", "audio", "done"]


# --- Reading the reply out of the JSON while it is written ----------------------------


def read_all(chunks):
    from app.replystream import ReplyFieldReader

    reader = ReplyFieldReader()
    return "".join(reader.feed(c) for c in chunks), reader.done


def test_reply_reader_returns_text_as_it_arrives_and_stops_at_the_closing_quote():
    raw = '{"reply": "Nice! What did you do?", "corrections": [{"original": "a"}]}'
    for size in (1, 2, 3, 7, 1000):  # any way of cutting the stream into chunks
        chunks = [raw[i : i + size] for i in range(0, len(raw), size)]
        assert read_all(chunks) == ("Nice! What did you do?", True)


def test_reply_reader_decodes_escapes_even_when_they_are_cut_in_two():
    raw = '{"reply":"She said \\"hi\\"\\nTab\\there \\u00e9 \\ud83d\\ude00 end","corrections":[]}'
    expected = 'She said "hi"\nTab\there é \U0001f600 end'
    for size in (1, 2, 5, 1000):
        chunks = [raw[i : i + size] for i in range(0, len(raw), size)]
        assert read_all(chunks) == (expected, True)


def test_reply_reader_waits_for_the_key_and_is_not_confused_by_the_corrections():
    from app.replystream import ReplyFieldReader

    reader = ReplyFieldReader()
    assert reader.feed('{"corrections": [{"explanation": "say \\"reply\\": ok"}], "rep') == ""
    assert not reader.done
    assert reader.feed('ly": "Hello there."}') == "Hello there."
    assert reader.done and reader.feed("more") == ""


def test_early_events_cut_sentences_only_at_a_closing_mark_and_never_lose_words():
    from app.replystream import ReplyEnd
    from app.schemas import TutorTurn
    from app.streaming import Sentence, early_events

    async def run(pieces):
        async def gen():
            for p in pieces:
                yield p

        return [e async for e in early_events(gen())]

    reply = "Well, Mr. Rao said it costs 3.5 rupees. Is that fine? Yes"
    turn = TutorTurn(reply=reply, corrections=[])
    pieces = [reply[i : i + 4] for i in range(0, len(reply), 4)]
    got = asyncio.run(run([*pieces, ReplyEnd(), turn]))
    assert [e.text for e in got if isinstance(e, Sentence)] == [
        "Well, Mr. Rao said it costs 3.5 rupees.",
        "Is that fine?",
        "Yes",
    ]
    assert got[-1] is turn
    # If the early text were shorter than the validated reply, the rest is still spoken.
    short = asyncio.run(run(["Hi there. ", turn]))
    assert [e.text for e in short if isinstance(e, Sentence)][-1] == "Yes"


def test_early_stream_a_save_failure_after_speech_has_its_own_code(client, fakes, monkeypatch):
    def broken(*args, **kwargs):
        raise RuntimeError("database is locked")

    monkeypatch.setattr("app.turns.save_turn", broken)
    got = lines(early(client, new_session(client)))
    assert got[-1] == {"type": "error", "code": "internal_error"}
    assert "turn" not in [line["type"] for line in got]


def test_early_stream_a_refusal_after_speech_is_tutor_refused(client, fakes):
    from app.streaming import error_code
    from app.tutor import TutorRefused

    assert error_code(TutorRefused("no")) == "tutor_refused"
