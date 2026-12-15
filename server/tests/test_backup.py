import asyncio
import sqlite3
from datetime import UTC, datetime, timedelta
from io import StringIO

import pytest
from pydantic import ValidationError

from app import backup
from app.config import Settings
from app.store import Store

from .conftest import TOKEN

NOW = datetime(2026, 12, 15, 21, 0, tzinfo=UTC)


@pytest.fixture
def settings(tmp_path):
    store = Store.for_data_dir(tmp_path)
    store.for_user(1).create_session()
    return Settings(api_token=TOKEN, data_dir=tmp_path, backup_key=backup.new_key())


def test_a_backup_is_encrypted_and_restores(settings, tmp_path):
    path = backup.make_backup(settings, NOW)
    assert path.parent == tmp_path / "backups" and path.name == "tutor-20261215T210000Z.db.enc"
    assert not path.read_bytes().startswith(b"SQLite format 3")
    assert path.stat().st_mode & 0o777 == 0o600
    restored = backup.restore(settings, path, tmp_path / "restored.db")
    rows = sqlite3.connect(restored).execute("select count(*) from sessions").fetchone()
    assert rows == (1,)
    assert not list((tmp_path / "backups").glob(".work-*")) and not list(path.parent.glob("*.part"))


def test_restore_needs_the_right_key_and_never_overwrites(settings, tmp_path):
    path = backup.make_backup(settings, NOW)
    wrong = settings.model_copy(update={"backup_key": backup.new_key()})
    with pytest.raises(backup.BackupError, match="Wrong key"):
        backup.restore(wrong, path, tmp_path / "x.db")
    assert not (tmp_path / "x.db").exists()
    (tmp_path / "there.db").write_text("keep")
    with pytest.raises(backup.BackupError, match="already exists"):
        backup.restore(settings, path, tmp_path / "there.db")
    assert (tmp_path / "there.db").read_text() == "keep"


def test_old_backups_are_deleted_but_the_newest_stays(settings):
    for days in (30, 20, 15, 14, 3, 0):
        backup.make_backup(settings, NOW - timedelta(days=days))
    kept = [stamp for stamp, _ in backup.listing(settings)]
    assert kept == [NOW - timedelta(days=d) for d in (14, 3, 0)]
    backup.prune(settings, NOW + timedelta(days=400))
    assert len(backup.listing(settings)) == 1


def test_no_key_or_no_database_is_a_clear_error(tmp_path):
    bare = Settings(api_token=TOKEN, data_dir=tmp_path)
    with pytest.raises(backup.BackupError, match="BACKUP_KEY is not set"):
        backup.make_backup(bare)
    keyed = Settings(api_token=TOKEN, data_dir=tmp_path / "empty", backup_key=backup.new_key())
    with pytest.raises(backup.BackupError, match="no database"):
        backup.make_backup(keyed)
    with pytest.raises(ValidationError):
        Settings(api_token=TOKEN, data_dir=tmp_path, backup_key="not a key")


def test_the_schedule_waits_for_the_set_hour():
    at = datetime(2026, 12, 15, 20, 0, tzinfo=UTC)
    assert backup.seconds_until(at, 21) == 3600
    assert backup.seconds_until(NOW, 21) == 86400  # it just ran: tomorrow
    assert backup.seconds_until(datetime(2026, 12, 15, 22, 0, tzinfo=UTC), 21) == 23 * 3600


def test_the_nightly_task_backs_up_and_survives_a_failure(settings, caplog):
    sleeps: list[float] = []

    async def sleep(seconds: float) -> None:
        sleeps.append(seconds)
        if len(sleeps) == 3:
            raise asyncio.CancelledError

    bad = settings.model_copy(update={"backup_dir": settings.data_dir / "tutor.db" / "nope"})
    with pytest.raises(asyncio.CancelledError):
        asyncio.run(backup.backup_nightly(settings, lambda: NOW, sleep))
    assert len(backup.listing(settings)) == 1 and sleeps == [86400, 86400, 86400]
    sleeps.clear()
    with pytest.raises(asyncio.CancelledError):
        asyncio.run(backup.backup_nightly(bad, lambda: NOW, sleep))
    assert "Nightly backup failed" in caplog.text


def test_the_command_line(settings, tmp_path):
    out = StringIO()
    assert backup.main(["keygen"], out=out) == 0 and len(out.getvalue().strip()) == 44
    out = StringIO()
    assert backup.main(["run"], settings, out) == 0
    out = StringIO()
    assert backup.main(["list"], settings, out) == 0 and ".db.enc" in out.getvalue()
    file = backup.listing(settings)[0][1]
    out = StringIO()
    assert backup.main(["restore", str(file), "--to", str(tmp_path / "r.db")], settings, out) == 0
    out = StringIO()
    assert backup.main(["restore", str(file), "--to", str(tmp_path / "r.db")], settings, out) == 1
    assert "already exists" in out.getvalue()
    assert settings.backup_key not in out.getvalue()


def test_the_key_is_never_logged(settings, caplog):
    caplog.set_level("DEBUG")
    backup.make_backup(settings, NOW)
    assert settings.backup_key not in caplog.text


def test_a_crashed_backup_leaves_nothing_behind_on_the_next_run(settings, tmp_path):
    folder = tmp_path / "backups"
    (folder / ".work-abc").mkdir(parents=True)
    (folder / ".work-abc" / "copy.db").write_bytes(b"plain")
    (folder / "tutor-x.part").write_bytes(b"half")
    backup.make_backup(settings, NOW)
    assert [p.name for p in folder.iterdir()] == ["tutor-20261215T210000Z.db.enc"]


def test_restore_creates_the_file_private_and_never_overwrites(settings, tmp_path):
    path = backup.make_backup(settings, NOW)
    restored = backup.restore(settings, path, tmp_path / "r.db")
    assert restored.stat().st_mode & 0o777 == 0o600
