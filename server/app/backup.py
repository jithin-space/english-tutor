"""Nightly encrypted backups of the database (ADR 0007, section 4).

    python -m app.backup keygen              a new key to put in BACKUP_KEY
    python -m app.backup run                 one backup now (the server also runs one each night)
    python -m app.backup list                the backups kept
    python -m app.backup restore FILE --to PATH   decrypt a backup into a new file

A backup is SQLite's online backup of tutor.db (safe while the server runs), checked with
`PRAGMA integrity_check`, then encrypted with BACKUP_KEY (Fernet: AES-128-CBC with HMAC) before
it is written, so the file on disk or on a copied volume holds no readable data. Files older
than BACKUP_KEEP_DAYS are deleted, so a person who was erased disappears from every backup once
that many days have passed. Voice recordings are not part of it. The key is never stored next
to the backups: keep a copy somewhere else, because without it a backup cannot be read."""

import argparse
import asyncio
import logging
import os
import re
import shutil
import sqlite3
import sys
import tempfile
from collections.abc import Callable
from datetime import UTC, datetime, timedelta
from pathlib import Path
from typing import TextIO

from cryptography.fernet import Fernet, InvalidToken

from .config import Settings, get_settings

log = logging.getLogger("english_tutor")

_NAME = re.compile(r"tutor-(\d{8}T\d{6})Z\.db\.enc")
_STAMP = "%Y%m%dT%H%M%S"


class BackupError(Exception):
    """A backup or restore that cannot be trusted. The message is safe to print."""


def new_key() -> str:
    return Fernet.generate_key().decode()


def backup_dir(settings: Settings) -> Path:
    return settings.backup_dir or settings.data_dir / "backups"


def _fernet(key: str | None) -> Fernet:
    if not key:
        raise BackupError("BACKUP_KEY is not set (make one with: python -m app.backup keygen)")
    try:
        return Fernet(key.encode())
    except ValueError as exc:
        raise BackupError("BACKUP_KEY is not a valid key") from exc


def make_backup(settings: Settings, now: datetime | None = None) -> Path:
    """Writes one encrypted backup and deletes the ones past the retention."""
    fernet = _fernet(settings.backup_key)
    source = settings.data_dir / "tutor.db"
    if not source.exists():
        raise BackupError("There is no database to back up yet")
    now = now or datetime.now(UTC)
    target_dir = backup_dir(settings)
    target_dir.mkdir(parents=True, exist_ok=True)
    sweep_leftovers(target_dir)
    with tempfile.TemporaryDirectory(dir=target_dir, prefix=".work-") as work:
        copy = Path(work) / "copy.db"
        src = sqlite3.connect(source)
        dst = sqlite3.connect(copy)
        try:
            src.backup(dst)
            check = dst.execute("PRAGMA integrity_check").fetchone()
        finally:
            dst.close()
            src.close()
        if check != ("ok",):
            raise BackupError("The copy failed SQLite's integrity check, so it was not kept")
        token = fernet.encrypt(copy.read_bytes())
    path = target_dir / f"tutor-{now.strftime(_STAMP)}Z.db.enc"
    partial = path.with_suffix(".part")
    partial.write_bytes(token)
    partial.chmod(0o600)
    partial.replace(path)
    prune(settings, now)
    return path


def sweep_leftovers(folder: Path) -> None:
    """Removes what a crashed backup left behind: a plain copy in `.work-*`, or a `.part`."""
    for path in folder.glob(".work-*"):
        shutil.rmtree(path, ignore_errors=True)
    for path in folder.glob("*.part"):
        path.unlink(missing_ok=True)


def listing(settings: Settings) -> list[tuple[datetime, Path]]:
    """The backups kept, oldest first."""
    found: list[tuple[datetime, Path]] = []
    folder = backup_dir(settings)
    if folder.is_dir():
        for path in folder.iterdir():
            match = _NAME.fullmatch(path.name)
            if match:
                stamp = datetime.strptime(match.group(1), _STAMP).replace(tzinfo=UTC)
                found.append((stamp, path))
    return sorted(found)


def prune(settings: Settings, now: datetime) -> list[Path]:
    """Deletes backups older than the retention. The newest one is always kept."""
    kept = listing(settings)
    horizon = now - timedelta(days=settings.backup_keep_days)
    removed: list[Path] = []
    for stamp, path in kept[:-1]:
        if stamp < horizon:
            path.unlink()
            removed.append(path)
    return removed


def restore(settings: Settings, backup: Path, to: Path) -> Path:
    """Decrypts a backup into a new file and checks it. Never overwrites."""
    fernet = _fernet(settings.backup_key)
    try:
        data = fernet.decrypt(backup.read_bytes())
    except InvalidToken as exc:
        raise BackupError("Wrong key, or the backup is damaged") from exc
    try:  # created private and exclusively: no readable moment, and never an overwrite
        fd = os.open(to, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    except FileExistsError as exc:
        raise BackupError(f"{to} already exists; choose a new name") from exc
    with os.fdopen(fd, "wb") as handle:
        handle.write(data)
    check = sqlite3.connect(to)
    try:
        ok = check.execute("PRAGMA integrity_check").fetchone() == ("ok",)
    finally:
        check.close()
    if not ok:
        to.unlink()
        raise BackupError("The decrypted file failed SQLite's integrity check")
    return to


def seconds_until(now: datetime, hour_utc: int) -> float:
    """Seconds until the next time the clock shows `hour_utc`:00 UTC (at least a minute)."""
    nxt = now.astimezone(UTC).replace(hour=hour_utc, minute=0, second=0, microsecond=0)
    if nxt <= now + timedelta(minutes=1):
        nxt += timedelta(days=1)
    return (nxt - now).total_seconds()


async def backup_nightly(
    settings: Settings,
    clock: Callable[[], datetime] = lambda: datetime.now(UTC),
    sleep: Callable[[float], object] = asyncio.sleep,
) -> None:
    """Runs a backup every night at BACKUP_HOUR_UTC. A failure is logged and tried again the
    next night; it never stops the server."""
    while True:
        await sleep(seconds_until(clock(), settings.backup_hour_utc))  # type: ignore[misc]
        try:
            path = await asyncio.to_thread(make_backup, settings, clock())
            log.info("Backup written: %s", path.name)
        except Exception:
            log.exception("Nightly backup failed")


def main(argv: list[str], settings: Settings | None = None, out: TextIO | None = None) -> int:
    out = out or sys.stdout
    parser = argparse.ArgumentParser(prog="python -m app.backup")
    sub = parser.add_subparsers(dest="command", required=True)
    sub.add_parser("keygen")
    sub.add_parser("run")
    sub.add_parser("list")
    rest = sub.add_parser("restore")
    rest.add_argument("file", type=Path)
    rest.add_argument("--to", type=Path, required=True)
    args = parser.parse_args(argv)
    if args.command == "keygen":
        print(new_key(), file=out)
        return 0
    settings = settings or get_settings()
    try:
        if args.command == "run":
            print(f"Backup written: {make_backup(settings)}", file=out)
        elif args.command == "list":
            for stamp, path in listing(settings):
                print(
                    f"{stamp:%Y-%m-%d %H:%M} UTC  {path.name}  {path.stat().st_size} bytes",
                    file=out,
                )
        else:
            print(f"Restored to {restore(settings, args.file, args.to)}", file=out)
    except BackupError as exc:
        print(f"Error: {exc}", file=out)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
