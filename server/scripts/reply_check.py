"""Runs a fixed set of learner turns through the real tutor and prints reply sizes.

For judging prompt changes (reply length, model, effort) on the same inputs. It makes
real, paid Claude calls: about ten short turns. Run it from `server/`, where `.env`
holds ANTHROPIC_API_KEY and API_TOKEN (the settings need both to load):

    python scripts/reply_check.py [model]

On the server, where the settings come from the container, the file goes in on stdin:

    docker compose exec -T api python - < scripts/reply_check.py

Each turn is sent with a one-message history, so it shows reply length and tone but not how
a reply follows earlier turns. Compare runs with the same model and effort, and run the
baseline twice: timing on ten turns is noisy.

It prints, per turn, the spoken reply, its word count, output tokens, cache reads and
seconds, then the averages. Compare runs by eye for quality: the replies should stay
warm, end with one question, and keep the corrections sensible.
"""

import asyncio
import logging
import statistics
import sys
import time

from app.config import get_settings
from app.schemas import Message
from app.streaming import split_sentences
from app.tutor import ClaudeTutor

LEARNER_TURNS = [
    "Yesterday I go to office and we discuss about the new project with client.",
    "The client want a mobile app for their delivery team, it should works offline.",
    "We are planning to use Kotlin and a small Python server.",
    "I am little worried because the deadline is very tight.",
    "My manager is agree with me, we will reduce the scope.",
    "On weekends I like to go for a walk with my family near the river.",
    "I don't know. Maybe.",
    "Last year I was travel to Germany for a conference about open source.",
    "I want to speak more fluently when I present to the clients.",
    "Can you help me with the pronunciation of the word geospatial?",
]


async def main(model: str) -> None:
    settings = get_settings()
    tutor = ClaudeTutor(model, turn_effort=settings.claude_turn_effort)
    words: list[int] = []
    first_words: list[int] = []
    seconds: list[float] = []
    for number, text in enumerate(LEARNER_TURNS, start=1):
        history = [Message(role="learner", text=text)]
        started = time.monotonic()
        turn = await tutor.respond(history, "", "", session_id="reply-check", tutor_name="Lily")
        elapsed = time.monotonic() - started
        count = len(turn.reply.split())
        first = len(split_sentences(turn.reply)[0].split())
        words.append(count)
        first_words.append(first)
        seconds.append(elapsed)
        print(f"{number:2}. [{count} words, first sentence {first}, {elapsed:.1f}s] {turn.reply}")
        for c in turn.corrections:
            print(f"      - {c.original!r} -> {c.corrected!r} ({c.pattern})")
    print(
        f"\n{model}: mean {statistics.mean(words):.0f} words (max {max(words)}), "
        f"first sentence mean {statistics.mean(first_words):.1f} words (max {max(first_words)}), "
        f"mean {statistics.mean(seconds):.1f}s per turn"
    )


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(message)s")
    asyncio.run(main(sys.argv[1] if len(sys.argv) > 1 else get_settings().claude_model))
