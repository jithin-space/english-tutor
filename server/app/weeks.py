"""Weekly totals and return rate for the beta (issue 239): numbers only, no names, no text.

Weeks are blocks of seven days that end today, so the last block is always the current one.
A person is "active" in a week if they had a practice session in it. The owner and other admins
are left out: they are the team, not beta testers. "Week N" of a cohort is days 7*N to 7*N+6
after the person joined; a person counts for that week only once those days are over."""

from dataclasses import dataclass
from datetime import date, timedelta
from zoneinfo import ZoneInfo

from .stats import local_day
from .store import PersonAccount, PersonSession

WEEKS = 6
RETURN_WEEKS = 3


@dataclass(frozen=True)
class WeekRow:
    start: date
    new_people: int
    active_people: int
    returned: list[int | None]  # percent back in week 1..3 after joining, None if not known yet


@dataclass(frozen=True)
class Weeks:
    rows: list[WeekRow]
    back_after_7: int | None  # percent, over everyone whose week 1 is over
    eligible: int


def _share(back: int, eligible: int) -> int | None:
    return round(back * 100 / eligible) if eligible else None


def build_weeks(
    accounts: list[PersonAccount], sessions: list[PersonSession], today: date, tz: ZoneInfo
) -> Weeks:
    people = [a for a in accounts if not a.is_admin]
    ids = {a.id for a in people}
    days: dict[int, set[date]] = {}
    for s in sessions:
        if s.user_id in ids:
            days.setdefault(s.user_id, set()).add(local_day(s.activity.started_at, tz))
    joined = {a.id: local_day(a.created_at, tz) for a in people}

    def back(user_id: int, week: int) -> bool | None:
        """Did they practise in week N after joining; None while that week is not over."""
        first = joined[user_id] + timedelta(days=7 * week)
        last = first + timedelta(days=6)
        if last > today:
            return None
        return any(first <= d <= last for d in days.get(user_id, set()))

    rows: list[WeekRow] = []
    for k in range(WEEKS):
        start = today - timedelta(days=7 * (WEEKS - k) - 1)
        end = start + timedelta(days=6)
        cohort = [u for u, j in joined.items() if start <= j <= end]
        returned: list[int | None] = []
        for week in range(1, RETURN_WEEKS + 1):
            known = [r for u in cohort if (r := back(u, week)) is not None]
            returned.append(_share(sum(known), len(known)))
        rows.append(
            WeekRow(
                start=start,
                new_people=len(cohort),
                active_people=sum(1 for u, d in days.items() if any(start <= x <= end for x in d)),
                returned=returned,
            )
        )
    known_all = [r for u in joined if (r := back(u, 1)) is not None]
    return Weeks(rows, _share(sum(known_all), len(known_all)), len(known_all))


def csv_text(weeks: Weeks) -> str:
    """Numbers only: one row per week, nothing about any person."""
    lines = [
        "week_start,new_people,active_people,back_week_1_percent,back_week_2_percent,back_week_3_percent"
    ]
    for row in weeks.rows:
        cells = ["" if v is None else str(v) for v in row.returned]
        lines.append(
            f"{row.start.isoformat()},{row.new_people},{row.active_people},{','.join(cells)}"
        )
    return "\n".join(lines) + "\n"
