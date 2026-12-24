"""The admin command line: `python -m app.admin ...`, run inside the container.

    invite NAME [--user ID] [--server URL] [--days N]   a new person (or phone) and its code
    list                                                people and their phones
    disable ID [--enable]                               turn a person off (or on again)
    make-admin ID [--remove]                            give or take admin rights
    limit ID N|default                                  one person's turns per day (0 = no limit)
    usage [--days N]                                    turns, speed and cost per person

It talks to the database directly, so it needs no token. It never prints a stored secret:
an invite code is shown once, when it is made."""

import argparse
import sys
from datetime import UTC, datetime, timedelta
from typing import TextIO
from urllib.parse import urlencode

from . import auth, cost
from .config import Settings, get_settings
from .metrics import percentile
from .schemas import validate_person_name
from .store import Store


def connect_link(server: str, code: str) -> str:
    return "englishtutor://connect?" + urlencode({"server": server.rstrip("/"), "code": code})


def join_link(server: str, code: str) -> str:
    """The https page that opens the app (app/join.py). The code sits after the `#`."""
    return f"{server.rstrip('/')}/join#" + urlencode({"server": server.rstrip("/"), "code": code})


def print_qr(link: str, out: TextIO) -> None:
    import qrcode

    qr = qrcode.QRCode(border=2)
    qr.add_data(link)
    qr.make(fit=True)
    qr.print_ascii(out=out, invert=True)


def _invite(store: Store, settings: Settings, args: argparse.Namespace, out: TextIO) -> int:
    if args.user is not None:
        user_id = args.user
    else:
        try:
            name = validate_person_name(args.name)  # the same rule as the admin page (#277)
        except ValueError as error:
            print(str(error), file=sys.stderr)
            return 2
        user_id = store.create_user(name)
    code = auth.new_invite_code()
    expires = datetime.now(UTC) + timedelta(days=args.days or settings.invite_days)
    if not store.create_invite(user_id, auth.hash_invite_code(code), expires):
        print(f"There is no user {user_id}.", file=sys.stderr)
        return 1
    print(f"User {user_id}. Invite code (shown once): {code}", file=out)
    print(f"Valid until {expires:%Y-%m-%d %H:%M} UTC, one use.", file=out)
    server = args.server or settings.public_url
    if server:
        link = connect_link(server, code)
        print(f"Link: {link}", file=out)
        print(f"Link to send by mail or chat: {join_link(server, code)}", file=out)
        print_qr(link, out)
    else:
        print("Add --server https://... (or set PUBLIC_URL) to get a QR code.", file=out)
    return 0


def _list(store: Store, out: TextIO) -> int:
    print(f"{'id':>3}  {'name':<20} {'admin':<5} {'phones':>6}  status", file=out)
    for u in store.list_users():
        print(
            f"{u.id:>3}  {u.display_name:<20} {'yes' if u.is_admin else '':<5} "
            f"{u.devices:>6}  {'disabled' if u.disabled else 'active'}",
            file=out,
        )
    return 0


def _flag(ok: bool, user_id: int, message: str, out: TextIO) -> int:
    if not ok:
        print(f"There is no user {user_id}.", file=sys.stderr)
        return 1
    print(message, file=out)
    return 0


def _usage(store: Store, settings: Settings, days: int, out: TextIO) -> int:
    since = datetime.now(UTC) - timedelta(days=days)
    prices = cost.Prices(
        settings.claude_price_input,
        settings.claude_price_cache_read,
        settings.claude_price_cache_write,
        settings.claude_price_output,
    )
    samples = store.admin_metric_samples(since)
    calls = store.admin_claude_calls(since)
    print(f"Last {days} days", file=out)
    print(f"{'id':>3}  {'name':<20} {'turns':>6} {'failed':>6} {'p95 s':>6} {'cost':>9}", file=out)
    for u in store.list_users():
        mine = [s for s in samples if s.user_id == u.id]
        slow = percentile([s.total_ms for s in mine if not s.failed and s.total_ms], 0.95)
        spent = cost.usd([c for c in calls if c.user_id == u.id], prices)
        print(
            f"{u.id:>3}  {u.display_name:<20} {len(mine):>6} {sum(s.failed for s in mine):>6} "
            f"{'-' if slow is None else f'{slow / 1000:.1f}':>6} "
            f"{'-' if spent is None else f'${spent:.3f}':>9}",
            file=out,
        )
    return 0


def parser() -> argparse.ArgumentParser:
    top = argparse.ArgumentParser(prog="python -m app.admin", description=__doc__)
    sub = top.add_subparsers(dest="command", required=True)
    invite = sub.add_parser("invite", help="make a new person and an invite code")
    invite.add_argument("name", nargs="?", default="New learner")
    invite.add_argument("--user", type=int, help="a code for another phone of this person")
    invite.add_argument("--server", help="the https address the app connects to")
    invite.add_argument("--days", type=int, help="how long the code works")
    sub.add_parser("list", help="people and their phones")
    disable = sub.add_parser("disable", help="turn a person off")
    disable.add_argument("user", type=int)
    disable.add_argument("--enable", action="store_true", help="turn them on again")
    admin = sub.add_parser("make-admin", help="give admin rights")
    admin.add_argument("user", type=int)
    admin.add_argument("--remove", action="store_true", help="take admin rights away")
    limit = sub.add_parser("limit", help="set one person's daily turn limit")
    limit.add_argument("user", type=int)
    limit.add_argument("turns", help="a number (0 = no limit), or 'default' for the server setting")
    usage = sub.add_parser("usage", help="turns, speed and cost per person")
    usage.add_argument("--days", type=int, default=30)
    return top


def main(argv: list[str], settings: Settings | None = None, out: TextIO | None = None) -> int:
    out = out or sys.stdout
    args = parser().parse_args(argv)
    settings = settings or get_settings()
    store = Store.for_data_dir(settings.data_dir)
    match args.command:
        case "invite":
            return _invite(store, settings, args, out)
        case "list":
            return _list(store, out)
        case "disable":
            ok = store.set_disabled(args.user, not args.enable)
            return _flag(ok, args.user, f"User {args.user} {'on' if args.enable else 'off'}.", out)
        case "make-admin":
            ok = store.set_admin(args.user, not args.remove)
            word = "is no longer" if args.remove else "is now"
            return _flag(ok, args.user, f"User {args.user} {word} an admin.", out)
        case "limit":
            if args.turns == "default":
                value = None
            elif args.turns.isdigit():
                value = int(args.turns)
            else:
                print("Give a number (0 = no limit) or 'default'.", file=sys.stderr)
                return 2
            ok = store.set_daily_limit(args.user, value)
            what = "the server default" if value is None else (value or "no limit")
            return _flag(ok, args.user, f"User {args.user} may take {what} turns a day.", out)
        case "usage":
            return _usage(store, settings, args.days, out)
    return 2
