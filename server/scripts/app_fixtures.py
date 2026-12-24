"""Writes the server's real answers for the app's tests to tests/fixtures/app/.

    cd server && python scripts/app_fixtures.py

Run it again whenever tests/test_app_fixtures.py says the files are out of date, and commit the
result. The app's tests read these files instead of inventing answers."""

import sys
from pathlib import Path

root = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(root))

from tests.app_fixtures import build  # noqa: E402

target = root / "tests" / "fixtures" / "app"
target.mkdir(parents=True, exist_ok=True)
files = build()
for old in target.iterdir():
    if old.name not in files:
        old.unlink()
for name, text in files.items():
    (target / name).write_text(text, encoding="utf-8")
print(f"{len(files)} files in {target}")
