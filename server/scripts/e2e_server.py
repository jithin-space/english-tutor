"""A real server for the emulator journey test (docs/e2e.md): the real FastAPI app with the
test fakes for speech and the model, a temporary database, and one invite code per run.

    python scripts/e2e_server.py [--port 8099] [--host 0.0.0.0] [--seed N] [--public-url URL]

Prints `BASE_URL=...` and `INVITE_CODE=...` (one line each, then flushes) once the server is
up. The same seed gives the same replies. Run it from server/ with the dev extras installed.
Never use it with real data: the fakes answer for everyone."""

import argparse
import asyncio
import random
import secrets
import shutil
import sys
import tempfile
from datetime import UTC, datetime, timedelta
from pathlib import Path

import uvicorn

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from app import auth  # noqa: E402
from app.config import Settings  # noqa: E402
from app.main import create_app  # noqa: E402
from app.store import Store  # noqa: E402
from tests.conftest import FakeSpeaker, FakeTranscriber, FakeTutor  # noqa: E402

SENTENCES = [
    "yesterday I go to office and meet my manager",
    "I am working on a project since three weeks",
    "my friend give me a advice about the job",
    "last week we discuss about the new plan",
]


def make_invite(data_dir: Path) -> str:
    """One new person with one invite code, made straight in the database."""
    store = Store.for_data_dir(data_dir)
    code = auth.new_invite_code()
    user_id = store.create_user("E2E Learner")
    store.create_invite(user_id, auth.hash_invite_code(code), datetime.now(UTC) + timedelta(days=1))
    return code


async def serve(args: argparse.Namespace, data_dir: Path) -> None:
    transcriber = FakeTranscriber()
    transcriber.text = random.Random(args.seed).choice(SENTENCES)
    # The owner token is made per run and never printed: the journey uses only the invite code.
    settings = Settings(api_token=secrets.token_urlsafe(32), data_dir=data_dir)
    app = create_app(settings, transcriber=transcriber, tutor=FakeTutor(), speaker=FakeSpeaker())
    config = uvicorn.Config(app, host=args.host, port=args.port, log_level="warning")
    server = uvicorn.Server(config)
    task = asyncio.create_task(server.serve())
    while not server.started:
        if task.done():
            raise SystemExit("The server did not start.")
        await asyncio.sleep(0.05)
    local = "127.0.0.1" if args.host == "0.0.0.0" else args.host  # noqa: S104
    print(f"BASE_URL={args.public_url or f'http://{local}:{args.port}'}", flush=True)
    print(f"INVITE_CODE={make_invite(data_dir)}", flush=True)
    await task


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8099)
    parser.add_argument("--seed", type=int, default=1)
    parser.add_argument("--public-url", help="the address the app uses, e.g. http://10.0.2.2:8099")
    args = parser.parse_args()
    data_dir = Path(tempfile.mkdtemp(prefix="e2e-server-"))
    try:
        asyncio.run(serve(args, data_dir))
    except KeyboardInterrupt:
        pass
    finally:
        shutil.rmtree(data_dir, ignore_errors=True)


if __name__ == "__main__":
    main()
