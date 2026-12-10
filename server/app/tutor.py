"""The tutor's brain: Claude turns a learner transcript into a reply and corrections."""

from typing import Literal, Protocol, TypeVar

import anthropic
import pydantic
from anthropic import omit
from anthropic.types.beta import BetaMessageParam, BetaTextBlockParam
from pydantic import BaseModel

from .schemas import Greeting, Message, SessionReview, TutorTurn

SYSTEM_PROMPT = """\
You are a friendly English speaking tutor in a voice conversation. The learner is an \
adult professional who wants to speak English fluently and confidently at work and in \
daily life.

How you talk:
- Your reply is spoken aloud, so write plain sentences: no lists, markdown, emoji or \
stage directions. Keep it to two to four short sentences.
- The learner should do most of the talking. End every reply with one open \
follow-up question about what they just said.
- If their answer was clear and confident, go deeper on the topic. If it was very short \
or hard to follow, rephrase your question more simply or move to an easier topic.
- Speak naturally, at a slightly slower pace, using everyday vocabulary.

How you correct:
- Correct only the learner's latest message. Earlier messages were already corrected.
- Give at most two corrections, only for mistakes a listener would notice: grammar, \
word choice, word order, articles, tenses. Skip tiny slips. If there is nothing worth \
correcting, return an empty list.
- Corrections are shown on screen, so do not mention them in your spoken reply.
- The one exception is a likely pronunciation problem. The learner's words come from \
speech-to-text, so ignore punctuation and capital letters, but if a word looks misheard \
(a real word that makes no sense there), record it with the pattern "pronunciation" and \
also ask them, in your spoken reply, to say that word again.\
"""

SUMMARY_PROMPT = """\
The practice session below has ended. Do two things.

1. Write an encouraging, honest end-of-session summary for the learner: what went \
well, the recurring error patterns with a real example and the fix for each, and one \
or two things to focus on next time. Use simple English.

2. Update the learner's profile with durable facts from this session: their work, \
goals, people they talk with, upcoming events (with dates if given), interests and \
situations they find hard. Skip one-off details and passing moods. Compare with the \
known facts: reuse a fact's key to update it when it has changed, remove a fact that \
is no longer true, and add only genuinely new facts. Return an empty list if nothing \
durable was said.\
"""

GREETING_PROMPT = """\
You are a friendly English speaking tutor starting a new voice practice session. \
Using what you know about the learner, open with one or two short, warm spoken \
sentences that end with a personal question, for example about an upcoming event they \
mentioned or something from last time ("How did the client call go?"). Plain \
sentences only: no lists, markdown or emoji.\
"""

# Models that accept server-side refusal fallbacks with the "default" routing.
_FALLBACK_MODELS = {"claude-opus-5-5", "claude-opus-5", "claude-sonnet-5-5", "claude-fable-5-2"}
# Models that accept {"role": "system"} messages inside `messages`. On others the
# coaching note goes into the system prompt instead (it then skips prompt caching).
_SYSTEM_MESSAGE_MODELS = {
    "claude-opus-5-5",
    "claude-opus-5",
    "claude-opus-4-8",
    "claude-sonnet-5-5",
    "claude-haiku-5-5",
    "claude-fable-5-2",
    "claude-fable-5-1",
    "claude-fable-5",
}
GREETING_TIMEOUT_SECONDS = 10.0
_FALLBACK_BETA = "server-side-fallback-2026-07-01"


T = TypeVar("T", bound=BaseModel)
Effort = Literal["low", "medium", "high", "xhigh", "max"]


class TutorRefused(RuntimeError):
    """Claude declined to answer this turn."""


class TutorUnavailable(RuntimeError):
    """The Claude API could not be reached or returned an error."""


class Tutor(Protocol):
    async def respond(
        self, history: list[Message], learner_notes: str, coaching: str
    ) -> TutorTurn: ...

    async def summarize(self, history: list[Message], known_facts: str) -> SessionReview: ...

    async def greet(self, learner_notes: str) -> str: ...


def _to_claude_messages(history: list[Message]) -> list[BetaMessageParam]:
    messages: list[BetaMessageParam] = []
    for m in history:
        if m.role == "learner":
            messages.append({"role": "user", "content": m.text})
        else:
            messages.append({"role": "assistant", "content": m.text})
    return messages


class ClaudeTutor:
    def __init__(
        self,
        model: str,
        turn_effort: Effort = "low",
        summary_effort: Effort = "medium",
        fallbacks: bool = True,
        client: anthropic.AsyncAnthropic | None = None,
    ) -> None:
        self._client = client or anthropic.AsyncAnthropic()
        self._model = model
        self._turn_effort: Effort = turn_effort
        self._summary_effort: Effort = summary_effort
        self._use_fallbacks = fallbacks and model in _FALLBACK_MODELS
        self._system_messages = model in _SYSTEM_MESSAGE_MODELS

    async def _parse(
        self,
        *,
        system: str | list[BetaTextBlockParam],
        messages: list[BetaMessageParam],
        effort: Effort,
        output_format: type[T],
        timeout: float | None = None,
    ) -> T:
        client = (
            self._client.with_options(timeout=timeout, max_retries=0) if timeout else self._client
        )
        try:
            response = await client.beta.messages.parse(
                model=self._model,
                max_tokens=16000,
                system=system,
                messages=messages,
                output_config={"effort": effort},
                output_format=output_format,
                cache_control={"type": "ephemeral"},
                betas=[_FALLBACK_BETA] if self._use_fallbacks else omit,
                fallbacks="default" if self._use_fallbacks else omit,
            )
        except anthropic.APIError as exc:
            raise TutorUnavailable(f"Claude API error: {type(exc).__name__}") from exc
        except pydantic.ValidationError as exc:
            # The reply did not match the schema (e.g. a constraint the API could
            # not enforce): treat it like a declined answer, not a crash.
            raise TutorRefused(
                f"Claude's reply did not match the schema: {exc.error_count()} errors"
            ) from exc
        parsed = response.parsed_output
        if response.stop_reason == "refusal" or parsed is None:
            raise TutorRefused(f"Claude did not answer (stop_reason={response.stop_reason})")
        return parsed

    async def respond(self, history: list[Message], learner_notes: str, coaching: str) -> TutorTurn:
        """`learner_notes` is stable for the session and goes in the system prompt;
        `coaching` changes every turn, so it is sent as a system message after the
        learner's latest message, which keeps the cached prefix intact."""
        system: list[BetaTextBlockParam] = [{"type": "text", "text": SYSTEM_PROMPT}]
        if learner_notes:
            notes = f"What you know about this learner:\n{learner_notes}"
            system.append({"type": "text", "text": notes})
        messages = _to_claude_messages(history)
        if coaching and self._system_messages:
            messages.append({"role": "system", "content": coaching})
        elif coaching:
            system.append({"type": "text", "text": coaching})
        return await self._parse(
            system=system,
            messages=messages,
            effort=self._turn_effort,
            output_format=TutorTurn,
        )

    async def summarize(self, history: list[Message], known_facts: str) -> SessionReview:
        transcript = "\n".join(
            f"{'Learner' if m.role == 'learner' else 'Tutor'}: {m.text}" for m in history
        )
        content = (
            f"Known facts about the learner (key [category]: fact):\n{known_facts or '(none)'}"
            f"\n\nSession transcript:\n{transcript or '(no turns)'}"
        )
        return await self._parse(
            system=SUMMARY_PROMPT,
            messages=[{"role": "user", "content": content}],
            effort=self._summary_effort,
            output_format=SessionReview,
        )

    async def greet(self, learner_notes: str) -> str:
        greeting = await self._parse(
            system=GREETING_PROMPT,
            messages=[{"role": "user", "content": learner_notes}],
            effort=self._turn_effort,
            output_format=Greeting,
            timeout=GREETING_TIMEOUT_SECONDS,  # don't hold up the session start
        )
        return greeting.text
