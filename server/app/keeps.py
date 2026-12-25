"""What Lilibo keeps: the ten things, in plain words, from one source (issue 261, notice 3).

The consent page, "See details" and Settings > "What Lilibo keeps" all show this list, which the
app gets from `GET /me/keeps`. `{tutor}` stands for the tutor's own name; the app fills it in.
A test (`tests/test_keeps.py`) fails when a table or a column of the turns is not classified
below, so a new kind of stored data cannot be added without appearing in this list. The wording
was approved by Jithin on 24 Dec 2026 and stays a draft until the paid legal check."""

from dataclasses import dataclass


@dataclass(frozen=True)
class Keep:
    id: str
    icon: str
    title: str
    text: str
    sees: str  # "you": only the learner (and the tutor); "operator": also the person who runs it


KEEPS: tuple[Keep, ...] = (
    Keep("voice", "mic", "Your voice", "Turned into text, then deleted right away.", "you"),
    Keep(
        "text",
        "chat",
        "What you say, as text",
        "Your sessions, with {tutor}'s replies and corrections. Sent to Anthropic's Claude to "
        "write {tutor}'s answers.",
        "you",
    ),
    Keep(
        "speak",
        "bars",
        "How you speak",
        "Word count, fillers, restarts, clarity and how long each answer is in seconds.",
        "operator",
    ),
    Keep(
        "mistakes",
        "pencil",
        "Your mistakes",
        "The kinds you repeat, with an example and a fix from your own sessions, and small "
        "facts {tutor} remembers about you (for example your goals).",
        "operator",
    ),
    Keep(
        "practice",
        "clock",
        "Your practice",
        "Days, times and minutes, streak, topics, and what you stopped in the middle.",
        "operator",
    ),
    Keep("plan", "plan", "{tutor}'s plan for you", "Your focus and next steps.", "operator"),
    Keep(
        "profile",
        "person",
        "Your profile",
        "Your answers, including your age group, and your consent.",
        "you",
    ),
    Keep(
        "wording",
        "bulb",
        "Wording tips",
        "Gentle tips about how you phrase requests, with a short sentence of yours as the example. "
        "Only you see them.",
        "you",
    ),
    Keep(
        "feedback",
        "star",
        "Your feedback",
        "Rating, topic, text, app version and phone model.",
        "operator",
    ),
    Keep(
        "app_runs",
        "gear",
        "How the app runs",
        "Reply speed, errors, app version, network type and cost, with no text.",
        "operator",
    ),
)

WHO_SEES: tuple[tuple[str, str], ...] = (
    (
        "Only you (and {tutor})",
        "Your voice (deleted right away), what you say as text, and your wording tips. What you "
        "say also goes to Anthropic's Claude to write {tutor}'s answers.",
    ),
    (
        "The person who runs Lilibo also sees, on their admin page",
        "Your practice numbers and how you speak in numbers (fillers, restarts, answer length), "
        "the kinds of mistakes you repeat, {tutor}'s plan as a focus and kinds of steps, your "
        "feedback, and how the app ran for you.",
    ),
    (
        "Our admin page never shows what you say",
        "Only the person who runs the server could reach the stored text, and only to fix a "
        "problem.",
    ),
)


# The server's own backups are also inside the disk snapshots of the host (Google Cloud keeps
# them 14 days, and a deleted one can sit up to 3 days more in the Recycle Bin), so an erased
# person's data can outlive our own backups by about this many days. Rounded up to 21.
HOST_SNAPSHOT_EXTRA_DAYS = 21


def always(backup_days: int) -> str:
    """The closing line. The number is BACKUP_KEEP_DAYS plus the host's snapshot time, so it
    cannot drift from the setting and says when erased data is gone from every backup."""
    return (
        "Export or erase everything in Settings; erased data leaves all backups within "
        f"{backup_days + HOST_SNAPSHOT_EXTRA_DAYS} days."
    )


# Every table, and the kind of data it holds. "internal" holds nothing a learner said, did or
# was: only account plumbing or the operator's own record.
TABLE_KINDS: dict[str, str] = {
    "users": "profile",
    "user_tokens": "profile",
    "invites": "profile",
    "user_profiles": "profile",
    "sessions": "practice",
    "turns": "text",
    "corrections": "mistakes",
    "error_log": "mistakes",
    "learner_facts": "mistakes",
    "activities": "practice",
    "learning_plans": "plan",
    "turn_metrics": "app_runs",
    "claude_calls": "app_runs",
    "lily_events": "app_runs",
    "feedback": "feedback",
    "daily_words": "practice",
    "practice_results": "mistakes",
    "tone_notes": "wording",
    "tone_tips": "wording",
    "admin_audit": "internal",
}

# The columns of `turns` hold three kinds of data, so each is classified (the other tables
# hold one kind each).
TURN_COLUMN_KINDS: dict[str, str] = {
    "id": "internal",
    "session_id": "practice",
    "created_at": "practice",
    "role": "text",
    "text": "text",
    "audio_path": "voice",
    "word_count": "speak",
    "filler_count": "speak",
    "restart_count": "speak",
    "clarity": "speak",
    "answer_ms": "speak",
    "idempotency_key": "internal",
    "end_session": "practice",
}

KINDS_WITHOUT_TABLE = {"voice"}  # files that are deleted at once
