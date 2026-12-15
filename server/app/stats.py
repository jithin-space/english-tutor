"""Daily practice streak and speaking stats.

The database sums each session's learner turns (`Store.practice_sessions`); this
module buckets those sessions into days in the learner's time zone and derives
the streaks and rates. It is pure, so tests pass a fixed `today`.
"""

from collections import defaultdict
from dataclasses import dataclass
from datetime import UTC, date, datetime, timedelta
from zoneinfo import ZoneInfo

from .schemas import DayStats, SpeakingRates, StatsOut


@dataclass(frozen=True)
class SessionActivity:
    """One practice session: it already has at least the minimum learner turns."""

    started_at: datetime  # UTC; naive values from SQLite are read as UTC
    learner_words: int
    fillers: int
    restarts: int
    minutes: float = 0.0  # session start to the learner's last turn, at most 60


def local_day(moment: datetime, tz: ZoneInfo) -> date:
    aware = moment if moment.tzinfo else moment.replace(tzinfo=UTC)
    return aware.astimezone(tz).date()


def current_streak(days: set[date], today: date) -> int:
    """Consecutive practice days ending today, or yesterday if today has none yet."""
    day = today if today in days else today - timedelta(days=1)
    streak = 0
    while day in days:
        streak += 1
        day -= timedelta(days=1)
    return streak


def longest_streak(days: set[date]) -> int:
    longest = run = 0
    previous: date | None = None
    for day in sorted(days):
        run = run + 1 if previous == day - timedelta(days=1) else 1
        longest = max(longest, run)
        previous = day
    return longest


def per_100_words(count: int, words: int) -> float | None:
    return round(count * 100 / words, 1) if words else None


def _rates(sessions: list[SessionActivity]) -> SpeakingRates:
    words = sum(s.learner_words for s in sessions)
    return SpeakingRates(
        learner_words=words,
        fillers_per_100_words=per_100_words(sum(s.fillers for s in sessions), words),
        restarts_per_100_words=per_100_words(sum(s.restarts for s in sessions), words),
    )


def compute_stats(sessions: list[SessionActivity], today: date, tz: ZoneInfo) -> StatsOut:
    by_day: dict[date, list[SessionActivity]] = defaultdict(list)
    for session in sessions:
        by_day[local_day(session.started_at, tz)].append(session)
    days = set(by_day)

    def window(first: int, last: int) -> list[SessionActivity]:
        """Sessions from `first` to `last` days ago, both included."""
        return [
            s
            for offset in range(last, first - 1, -1)
            for s in by_day.get(today - timedelta(days=offset), [])
        ]

    last_7_days = []
    for offset in range(6, -1, -1):
        day = today - timedelta(days=offset)
        rates = _rates(by_day.get(day, []))
        last_7_days.append(
            DayStats(
                date=day,
                sessions=len(by_day.get(day, [])),
                minutes=round(sum(s.minutes for s in by_day.get(day, [])), 1),
                **rates.model_dump(),
            )
        )

    return StatsOut(
        current_streak_days=current_streak(days, today),
        longest_streak_days=longest_streak(days),
        practised_today=today in days,
        practice_days_last_7=sum(1 for d in days if 0 <= (today - d).days < 7),
        practice_days_last_30=sum(1 for d in days if 0 <= (today - d).days < 30),
        total_sessions=len(sessions),
        total_learner_words=sum(s.learner_words for s in sessions),
        minutes_last_7=round(sum(d.minutes for d in last_7_days), 1),
        last_7_days=last_7_days,
        rates_last_7_days=_rates(window(0, 6)),
        rates_previous_7_days=_rates(window(7, 13)),
    )
