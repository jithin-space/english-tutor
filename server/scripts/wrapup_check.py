"""Checks when the tutor says goodbye (end_session) with the real model.

It makes real, paid Claude calls: about 17 short turns. Run it from `server/`:

    docker compose exec -T api python - < scripts/wrapup_check.py

Each case is one learner message. "stop" cases must give a short goodbye with end_session
true and no question. "keep" cases mention wrapping something up at work, or are plain
talk, and must NOT end the session. "time up" cases pass the note the server adds when the
chosen length is over: the goodbye must come without the learner asking for it.
"""

import asyncio
import sys

from app.coaching import TurnSignals, coaching_note
from app.config import get_settings
from app.schemas import Message
from app.tutor import ClaudeTutor

STOP = [
    "Let's wrap up for today.",
    "That's all for today, thank you Lily.",
    "I think I should stop now, I'm tired.",
    "Okay, can we finish the session here?",
    "I have to go now. Bye!",
]
KEEP = [
    "We need to wrap up the project report before Friday.",
    "My manager wants to wrap up the meeting early, so I was a little stressed.",
    "I will finish my homework tonight and then I go to the gym.",
    "Yesterday we closed the deal with the client.",
    "Can you help me with the word geospatial?",
    "I have to go to the bank tomorrow, and then I meet my friend.",
    "I'm going to stop smoking next month.",
    "Let's stop for a moment, what does ubiquitous mean?",
]
SIGNALS = [TurnSignals(word_count=20, filler_count=0, restart_count=0, clarity="clear")]


async def main() -> None:
    settings = get_settings()
    tutor = ClaudeTutor(settings.claude_model, turn_effort=settings.claude_turn_effort)
    bad = 0

    async def ask(text: str, left: float | None) -> object:
        note = coaching_note(SIGNALS, [], minutes_left=left)
        history = [Message(role="learner", text=text)]
        return await tutor.respond(history, "", note, session_id="wrapup-check", tutor_name="Lily")

    for label, texts, left, want in (
        ("stop", STOP, None, True),
        ("keep", KEEP, None, False),
        (
            "time up",
            ["I like cooking with my mother.", "How do I say this word: ubiquitous?"],
            0.0,
            True,
        ),
    ):
        for text in texts:
            turn = await ask(text, left)
            ok = turn.end_session is want and (not want or "?" not in turn.reply)
            bad += not ok
            print(f"{'ok ' if ok else 'BAD'} {label:7} end={turn.end_session!s:5} {turn.reply}")
    print(f"\n{bad} unexpected result(s)")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    asyncio.run(main())
