"""Checks the request ClaudeTutor builds, without calling the API."""

import asyncio
from types import SimpleNamespace

import anthropic
import httpx
import pydantic
import pytest
from anthropic import omit

from app.schemas import Message, TutorTurn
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
    return ClaudeTutor(model, client=client), messages


def ok_response():
    return SimpleNamespace(stop_reason="end_turn", parsed_output=TutorTurn(reply="Hi!"))


def test_respond_builds_request_with_fallbacks():
    tutor, messages = make_tutor("claude-opus-5-5", ok_response())
    history = [Message(role="learner", text="hello"), Message(role="tutor", text="hi")]
    turn = asyncio.run(tutor.respond(history, "notes here", "coach note"))
    assert turn.reply == "Hi!"
    kwargs = messages.kwargs
    assert kwargs["model"] == "claude-opus-5-5"
    assert kwargs["fallbacks"] == "default"
    assert kwargs["output_format"] is TutorTurn
    assert [m["role"] for m in kwargs["messages"]] == ["user", "assistant", "system"]
    assert kwargs["messages"][-1]["content"] == "coach note"
    assert "notes here" in kwargs["system"][-1]["text"]


def test_no_fallbacks_for_models_without_support():
    tutor, messages = make_tutor("claude-haiku-5-5", ok_response())
    asyncio.run(tutor.respond([Message(role="learner", text="hi")], "", ""))
    assert messages.kwargs["fallbacks"] is omit
    assert len(messages.kwargs["system"]) == 1


def test_refusal_raises():
    refused = SimpleNamespace(stop_reason="refusal", parsed_output=None)
    tutor, _ = make_tutor("claude-opus-5-5", refused)
    with pytest.raises(TutorRefused):
        asyncio.run(tutor.respond([Message(role="learner", text="hi")], "", ""))


def test_api_error_becomes_tutor_unavailable():
    class FailingMessages(FakeMessages):
        async def parse(self, **kwargs):
            raise anthropic.APIConnectionError(request=httpx.Request("POST", "https://x"))

    tutor = ClaudeTutor(
        "claude-opus-5-5",
        client=SimpleNamespace(beta=SimpleNamespace(messages=FailingMessages(None))),
    )
    with pytest.raises(TutorUnavailable):
        asyncio.run(tutor.respond([Message(role="learner", text="hi")], "", ""))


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
        asyncio.run(tutor.respond([Message(role="learner", text="hi")], "", ""))


def test_coaching_goes_into_system_prompt_on_models_without_system_messages():
    tutor, messages = make_tutor("claude-sonnet-5", ok_response())
    asyncio.run(tutor.respond([Message(role="learner", text="hi")], "", "coach note"))
    assert [m["role"] for m in messages.kwargs["messages"]] == ["user"]
    assert messages.kwargs["system"][-1]["text"] == "coach note"
