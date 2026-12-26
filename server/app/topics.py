"""A random topic for "Lily picks the topic" (issue 470).

The topic comes from a vetted list of plain, everyday talking points (`data/topics.json`), not
from Claude and not from the situation cards, so it is the same kind of choice for everyone. It
is picked at random, never one of the learner's last topics, and never the title of a card on
the Home sheet. Nothing about the learner is used, so nothing of theirs can reach the list."""

import json
import random
from pathlib import Path

DEFAULT_FILE = Path(__file__).parent / "data" / "topics.json"
RECENT_TOPICS = 10  # the learner's last sessions whose topic is not offered again


def load(path: Path | None = None) -> tuple[str, ...]:
    raw = json.loads((path or DEFAULT_FILE).read_text(encoding="utf-8"))["topics"]
    topics = tuple(" ".join(str(t).split()) for t in raw)
    if not topics or any(not t or len(t) > 100 for t in topics):
        raise ValueError("A topic is empty or longer than 100 characters")
    if len({t.lower() for t in topics}) != len(topics):
        raise ValueError("A topic is listed twice")
    return topics


def pick(
    recent: list[str],
    card_titles: list[str],
    topics: tuple[str, ...] | None = None,
    rng: random.Random | None = None,
) -> str:
    """One topic, at random, that is not among `recent` and not a card title. If every topic was
    used lately (a very long history), the least recent ones are offered again."""
    topics = topics or load()
    avoid = {t.lower() for t in card_titles}
    used = [t.lower() for t in recent]
    fresh = [t for t in topics if t.lower() not in avoid and t.lower() not in used]
    if not fresh:  # everything was used lately: only the very latest few are kept out
        latest = set(used[:3])
        fresh = [t for t in topics if t.lower() not in avoid and t.lower() not in latest]
    return (rng or random).choice(fresh or list(topics))
