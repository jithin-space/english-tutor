"""Checks the request ClaudeTutor builds, without calling the API."""

import asyncio
import json
import logging
from types import SimpleNamespace

import anthropic
import httpx
import pydantic
import pytest
from anthropic import omit
from anthropic.types.beta import BetaUsage
from pydantic import BaseModel

from app.schemas import Greeting, Message, SessionReview, TutorTurn
from app.tutor import ClaudeTutor, TutorRefused, TutorUnavailable


class FakeMessages:
    def __init__(self, response) -> None:
        self.response = response
        self.kwargs: dict = {}

    async def parse(self, **kwargs):
        self.kwargs = kwargs
        return self.response


def make_tutor(model: str, response) -> tuple[ClaudeTutor, FakeMessages]:
    messages = FakeMessages(response)
    client = SimpleNamespace(beta=SimpleNamespace(messages=messages))
    client.with_options = lambda **_: client
    return ClaudeTutor(model, client=client), messages


def usage(**overrides: int) -> BetaUsage:
    counts = {"input_tokens": 40, "output_tokens": 30, "cache_creation_input_tokens": 0}
    counts.update(cache_read_input_tokens=900, **overrides)
    return BetaUsage(**counts)


def ok_response(parsed: BaseModel | None = None):
    return SimpleNamespace(
        stop_reason="end_turn",
        parsed_output=parsed or TutorTurn(reply="Hi!"),
        model="claude-opus-5-5",
        usage=usage(),
    )


def test_respond_builds_request_with_fallbacks():
    tutor, messages = make_tutor("claude-opus-5-5", ok_response())
    history = [
        Message(role="learner", text="hello"),
        Message(role="tutor", text="hi"),
        Message(role="learner", text="how are you"),
    ]
    turn = asyncio.run(
        tutor.respond(history, "notes here", "coach note", session_id="s1", tutor_name="Lily")
    )
    assert turn.reply == "Hi!"
    kwargs = messages.kwargs
    assert kwargs["model"] == "claude-opus-5-5"
    assert kwargs["fallbacks"] == "default"
    assert kwargs["output_format"] is TutorTurn
    assert [m["role"] for m in kwargs["messages"]] == ["user", "assistant", "user", "system"]
    assert kwargs["messages"][-1]["content"] == "coach note"
    assert "notes here" in kwargs["system"][-1]["text"]


def test_no_fallbacks_for_models_without_support():
    tutor, messages = make_tutor("claude-haiku-5-5", ok_response())
    asyncio.run(
        tutor.respond(
            [Message(role="learner", text="hi")], "", "", session_id="s1", tutor_name="Lily"
        )
    )
    assert messages.kwargs["fallbacks"] is omit
    assert len(messages.kwargs["system"]) == 1


def test_refusal_raises():
    refused = SimpleNamespace(
        stop_reason="refusal", parsed_output=None, model="claude-opus-5-5", usage=usage()
    )
    tutor, _ = make_tutor("claude-opus-5-5", refused)
    with pytest.raises(TutorRefused):
        asyncio.run(
            tutor.respond(
                [Message(role="learner", text="hi")], "", "", session_id="s1", tutor_name="Lily"
            )
        )


def test_api_error_becomes_tutor_unavailable():
    class FailingMessages(FakeMessages):
        async def parse(self, **kwargs):
            raise anthropic.APIConnectionError(request=httpx.Request("POST", "https://x"))

    tutor = ClaudeTutor(
        "claude-opus-5-5",
        client=SimpleNamespace(beta=SimpleNamespace(messages=FailingMessages(None))),
    )
    with pytest.raises(TutorUnavailable):
        asyncio.run(
            tutor.respond(
                [Message(role="learner", text="hi")], "", "", session_id="s1", tutor_name="Lily"
            )
        )


def test_prompt_corrects_only_latest_message():
    from app.tutor import SYSTEM_PROMPT

    assert "only the learner's latest message" in SYSTEM_PROMPT


def test_schema_mismatch_becomes_refusal():
    class BadSchema(FakeMessages):
        async def parse(self, **kwargs):
            raise pydantic.ValidationError.from_exception_data("TutorTurn", [])

    tutor = ClaudeTutor(
        "claude-opus-5-5", client=SimpleNamespace(beta=SimpleNamespace(messages=BadSchema(None)))
    )
    with pytest.raises(TutorRefused):
        asyncio.run(
            tutor.respond(
                [Message(role="learner", text="hi")], "", "", session_id="s1", tutor_name="Lily"
            )
        )


def test_coaching_goes_after_the_breakpoint_on_models_without_system_messages():
    tutor, messages = make_tutor("claude-sonnet-5", ok_response())
    history = [Message(role="learner", text="hi")]
    asyncio.run(tutor.respond(history, "", "coach note", session_id="s1", tutor_name="Lily"))
    sent = messages.kwargs["messages"]
    assert [m["role"] for m in sent] == ["user"]
    learner, coaching = sent[0]["content"]
    assert learner == {"type": "text", "text": "hi", "cache_control": {"type": "ephemeral"}}
    assert coaching == {"type": "text", "text": "coach note"}
    assert all("coach note" not in block["text"] for block in messages.kwargs["system"])


SESSION = [
    Message(role="learner", text="(The learner joins the session.)"),
    Message(role="tutor", text="Hi! How was your week?"),
    Message(role="learner", text="It was busy, I go to office every day."),
    Message(role="tutor", text="What kept you busy?"),
    Message(role="learner", text="A client project with a tight deadline."),
]


def request_for(model: str, history: list[Message], coaching: str) -> dict:
    tutor, messages = make_tutor(model, ok_response())
    asyncio.run(
        tutor.respond(
            history, "Works as a developer.", coaching, session_id="s1", tutor_name="Lily"
        )
    )
    return messages.kwargs


def without_breakpoints(value):
    """The bytes the API caches on: the same blocks with cache_control left out."""
    if isinstance(value, dict):
        return {k: without_breakpoints(v) for k, v in value.items() if k != "cache_control"}
    if isinstance(value, list):
        return [without_breakpoints(v) for v in value]
    return value


@pytest.mark.parametrize("model", ["claude-opus-5-5", "claude-sonnet-5"])
def test_prefix_is_byte_identical_from_one_turn_to_the_next(model):
    """Turn N's breakpoint sits on the learner's latest words, so turn N+1 must
    repeat every byte up to there, while the coaching note changes."""
    turn_n = request_for(model, SESSION[:3], "Ask a follow-up question.")
    turn_next = request_for(model, SESSION, "Go deeper on this topic.")

    def dump(value) -> str:
        return json.dumps(without_breakpoints(value), sort_keys=True)

    assert dump(turn_n["system"]) == dump(turn_next["system"])
    cached = turn_n["messages"][:3]
    # What turn N wrote to the cache ends at its breakpoint: the learner's text block.
    cached[-1] = {"role": "user", "content": cached[-1]["content"][:1]}
    assert dump(cached) == dump(turn_next["messages"][:3])
    assert turn_n["system"][-1]["cache_control"] == {"type": "ephemeral"}
    assert turn_next["messages"][4]["content"][0]["cache_control"] == {"type": "ephemeral"}


@pytest.mark.parametrize("model", ["claude-opus-5-5", "claude-sonnet-5", "my-custom-model"])
def test_turn_uses_two_explicit_breakpoints_and_no_automatic_one(model):
    sent = request_for(model, SESSION, "Go deeper.")
    assert "cache_control" not in sent
    marked = json.dumps(sent["system"]).count("cache_control") + json.dumps(sent["messages"]).count(
        "cache_control"
    )
    assert marked == 2  # the API allows four
    assert sent["model"] == model


def test_respond_needs_the_learner_to_speak_last():
    tutor, _ = make_tutor("claude-opus-5-5", ok_response())
    with pytest.raises(ValueError):
        asyncio.run(tutor.respond(SESSION[:2], "", "", session_id="s1", tutor_name="Lily"))


def test_summary_and_greeting_skip_caching():
    review = SessionReview(
        summary="Good.", strengths=[], errors=[], focus_next=[], profile_updates=[]
    )
    tutor, messages = make_tutor("claude-opus-5-5", ok_response(review))
    asyncio.run(tutor.summarize(SESSION, "", session_id="s1"))
    assert "cache_control" not in json.dumps(messages.kwargs, default=str)

    tutor, messages = make_tutor("claude-opus-5-5", ok_response(Greeting(text="Hello!")))
    asyncio.run(tutor.greet("Works as a developer.", session_id="s1", tutor_name="Lily"))
    assert "cache_control" not in json.dumps(messages.kwargs, default=str)


def test_usage_is_logged_without_learner_text(caplog):
    tutor, _ = make_tutor("claude-opus-5-5", ok_response())
    with caplog.at_level(logging.INFO, logger="app.tutor"):
        asyncio.run(
            tutor.respond(
                SESSION, "Works as a developer.", "", session_id="abc123", tutor_name="Lily"
            )
        )
    [record] = [r for r in caplog.records if r.getMessage().startswith("claude_usage")]
    line = record.getMessage()
    for part in ("call=turn", "session=abc123", "model=claude-opus-5-5", "input=40"):
        assert part in line
    assert "cache_write=0" in line and "cache_read=900" in line and "output=30" in line
    assert "client project" not in line and "developer" not in line


def test_prompt_limits_the_spoken_reply_to_about_forty_words():
    """Voice time grows with reply length, so the length limit is part of the contract."""
    from app.tutor import SYSTEM_PROMPT

    assert "one to three short sentences" in SYSTEM_PROMPT
    assert "40 words" in SYSTEM_PROMPT


def test_name_goes_into_the_system_prompt_as_a_label_for_turns_and_greeting():
    tutor, messages = make_tutor("claude-opus-5-5", ok_response())
    asyncio.run(tutor.respond(SESSION, "", "", session_id="s1", tutor_name="Maya"))
    assert 'Your name is "Maya".' in messages.kwargs["system"][0]["text"]

    tutor, messages = make_tutor("claude-opus-5-5", ok_response(Greeting(text="Hello!")))
    asyncio.run(tutor.greet("Works as a developer.", session_id="s1", tutor_name="Maya"))
    assert 'Your name is "Maya".' in messages.kwargs["system"]


@pytest.mark.parametrize(
    ("error", "code"),
    [
        (anthropic.APITimeoutError(request=httpx.Request("POST", "https://x")), "tutor_timeout"),
        (
            anthropic.APIConnectionError(request=httpx.Request("POST", "https://x")),
            "tutor_unreachable",
        ),
        (
            anthropic.InternalServerError(
                "boom",
                response=httpx.Response(500, request=httpx.Request("POST", "https://x")),
                body=None,
            ),
            "tutor_unavailable",
        ),
        (
            anthropic.RateLimitError(
                "slow down",
                response=httpx.Response(429, request=httpx.Request("POST", "https://x")),
                body=None,
            ),
            "tutor_busy",
        ),
        (
            anthropic.InternalServerError(
                "overloaded",
                response=httpx.Response(529, request=httpx.Request("POST", "https://x")),
                body=None,
            ),
            "tutor_busy",
        ),
        (
            anthropic.AuthenticationError(
                "bad key",
                response=httpx.Response(401, request=httpx.Request("POST", "https://x")),
                body=None,
            ),
            "server_misconfigured",
        ),
    ],
)
def test_tutor_unavailable_says_why(error, code):
    class FailingMessages(FakeMessages):
        async def parse(self, **kwargs):
            raise error

    tutor = ClaudeTutor(
        "claude-opus-5-5",
        client=SimpleNamespace(beta=SimpleNamespace(messages=FailingMessages(None))),
    )
    with pytest.raises(TutorUnavailable) as caught:
        asyncio.run(
            tutor.respond(
                [Message(role="learner", text="hi")], "", "", session_id="s1", tutor_name="Lily"
            )
        )
    assert caught.value.code == code


# --- respond_stream (ADR 0005 phase 2) -------------------------------------------------


class FakeStreamManager:
    def __init__(self, chunks: list[str], response, error: Exception | None = None) -> None:
        self.chunks, self.response, self.error = chunks, response, error

    async def __aenter__(self):
        return self

    async def __aexit__(self, *exc):
        return False

    @property
    def text_stream(self):
        async def gen():
            for chunk in self.chunks:
                yield chunk
            if self.error:
                raise self.error

        return gen()

    async def get_final_message(self):
        return self.response


def make_streaming_tutor(chunks, response, error=None):
    seen: dict = {}

    def stream(**kwargs):
        seen.update(kwargs)
        return FakeStreamManager(chunks, response, error)

    messages = SimpleNamespace(stream=stream)
    client = SimpleNamespace(beta=SimpleNamespace(messages=messages))
    return ClaudeTutor("claude-opus-5-5", client=client), seen


async def collect(tutor):
    history = [Message(role="learner", text="hello")]
    return [
        item
        async for item in tutor.respond_stream(history, "", "", session_id="s1", tutor_name="Lily")
    ]


def test_respond_stream_gives_the_reply_text_then_the_end_then_the_turn():
    from app.replystream import ReplyEnd

    raw = '{"reply": "Hi there. How are you?", "corrections": []}'
    chunks = [raw[i : i + 5] for i in range(0, len(raw), 5)]
    tutor, seen = make_streaming_tutor(
        chunks, ok_response(TutorTurn(reply="Hi there. How are you?"))
    )
    items = asyncio.run(collect(tutor))
    assert "".join(i for i in items if isinstance(i, str)) == "Hi there. How are you?"
    assert sum(isinstance(i, ReplyEnd) for i in items) == 1
    assert isinstance(items[-1], TutorTurn) and items[-1].reply == "Hi there. How are you?"
    # Same request as the plain call: schema, effort, fallbacks.
    assert seen["output_format"] is TutorTurn and seen["fallbacks"] == "default"
    assert seen["output_config"] == {"effort": "low"}


def test_respond_stream_logs_when_the_first_words_came_without_the_text(caplog):
    raw = '{"reply": "Secret words here.", "corrections": []}'
    tutor, _ = make_streaming_tutor(
        [raw[:20], raw[20:]], ok_response(TutorTurn(reply="Secret words here."))
    )
    with caplog.at_level(logging.INFO, logger="app.tutor"):
        asyncio.run(collect(tutor))
    [line] = [r.getMessage() for r in caplog.records if "tutor_stream_timing" in r.getMessage()]
    for part in ("first_text_ms=", "first_reply_char_ms=", "reply_end_ms=", "output_tokens="):
        assert part in line
    assert "Secret" not in line


def test_respond_stream_maps_failures_like_respond():
    tutor, _ = make_streaming_tutor(
        ['{"reply": "Hi'],
        ok_response(),
        error=anthropic.APIConnectionError(request=httpx.Request("POST", "https://x")),
    )
    with pytest.raises(TutorUnavailable):
        asyncio.run(collect(tutor))
    refused = SimpleNamespace(
        stop_reason="refusal", parsed_output=None, model="claude-opus-5-5", usage=usage()
    )
    tutor, _ = make_streaming_tutor([], refused)
    with pytest.raises(TutorRefused):
        asyncio.run(collect(tutor))


def test_a_schema_failure_keeps_the_learners_words_out_of_the_traceback():
    """A failed turn is logged with its traceback. The validation error quotes the reply it could
    not read, so it must not be chained behind TutorRefused."""
    import traceback

    secret = "private sister"

    class BadReply(FakeMessages):
        async def parse(self, **kwargs):
            TutorTurn.model_validate_json('{"' + secret + '": "x", "wrong": ')

    tutor = ClaudeTutor(
        "claude-opus-5-5", client=SimpleNamespace(beta=SimpleNamespace(messages=BadReply(None)))
    )
    with pytest.raises(TutorRefused) as caught:
        asyncio.run(
            tutor.respond(
                [Message(role="learner", text="hi")], "", "", session_id="s1", tutor_name="Lily"
            )
        )
    shown = "".join(traceback.format_exception(caught.value))
    assert secret not in shown
