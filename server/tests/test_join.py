"""The invite link page (issue 268): static, public, nothing third-party, code never sent."""

import json
import shutil
import subprocess

import pytest
from fastapi.testclient import TestClient

from app import admin_cli, join
from app.config import Settings
from app.main import create_app

from .conftest import TOKEN


@pytest.fixture
def client(tmp_path, fakes):
    transcriber, tutor, speaker = fakes
    app = create_app(
        Settings(api_token=TOKEN, data_dir=tmp_path),
        transcriber=transcriber,
        tutor=tutor,
        speaker=speaker,
    )
    with TestClient(app) as c:
        yield c


def test_the_page_needs_no_sign_in_and_loads_nothing_from_elsewhere(client):
    page = client.get("/join")
    assert page.status_code == 200 and page.headers["content-type"].startswith("text/html")
    assert "Open Lilibo" in page.text and "Get the app" in page.text
    policy = page.headers["content-security-policy"]
    assert "default-src 'none'" in policy and "script-src 'self'" in policy
    assert "frame-ancestors 'none'" in policy and "form-action 'none'" in policy
    assert page.headers["referrer-policy"] == "no-referrer"
    assert page.headers["x-content-type-options"] == "nosniff"
    # Only this server's one script; the download link is the only way out of the page.
    assert page.text.count("<script") == 1
    assert 'src="/join.js"' in page.text
    for word in ("googleapis", "gstatic", "cdn", "analytics", "<img", "<iframe"):
        assert word not in page.text
    assert "open this same link again" in page.text
    assert f'href="{join.DOWNLOAD_URL}"' in page.text


def test_the_script_is_served_from_the_same_server(client):
    script = client.get("/join.js")
    assert script.status_code == 200 and "javascript" in script.headers["content-type"]
    assert "location.hash" in script.text and "location.origin" in script.text
    assert "innerHTML" not in script.text and "eval(" not in script.text


def test_the_code_after_the_hash_never_reaches_the_server(client):
    # A browser strips the fragment before the request; the server has nothing to log.
    assert client.get("/join#code=ABCD-EFGH").status_code == 200
    assert client.get("/join?code=ABCD-EFGH").status_code == 200  # a query is just ignored
    assert "ABCD-EFGH" not in client.get("/join?code=ABCD-EFGH").text


def test_the_admin_invite_prints_the_https_link_next_to_the_qr():
    link = admin_cli.join_link("https://tutor.example.org/", "ABCD-EFGH")
    assert link == (
        "https://tutor.example.org/join#server=https%3A%2F%2Ftutor.example.org&code=ABCD-EFGH"
    )


GOOD = "englishtutor://connect?server=https%3A%2F%2Ft.example&code=ABCD-EFGH"


@pytest.mark.skipif(shutil.which("node") is None, reason="needs node")
@pytest.mark.parametrize(
    ("hash_part", "expected"),
    [
        (
            "server=https%3A%2F%2Ft.example&code=ABCD-EFGH",
            "englishtutor://connect?server=https%3A%2F%2Ft.example&code=ABCD-EFGH",
        ),
        ("code=ABCD-EFGH", "englishtutor://connect?server=https%3A%2F%2Ft.example&code=ABCD-EFGH"),
        ("server=https%3A%2F%2Fevil.example&code=ABCD-EFGH", None),  # another server
        ("server=https%3A%2F%2Ft.example&code=a%26server%3Dx", None),  # injected parameter
        ("server=https%3A%2F%2Ft.example&code=", None),
        ("server=https%3A%2F%2Ft.example", None),
        ("", None),
    ],
)
def test_the_script_only_builds_a_link_for_this_server_and_a_plain_code(hash_part, expected):
    harness = """
const els = {}; const get = (id) => (els[id] ||= { hidden: true, href: null });
global.document = { getElementById: get };
global.location = { protocol: "https:", origin: "https://t.example", hash: "#" + process.argv[2] };
eval(process.argv[1]);
const open = get("open");
console.log(JSON.stringify({ href: open.href, open: !open.hidden, bad: !get("bad").hidden }));
"""
    done = subprocess.run(
        ["node", "-e", harness, join.SCRIPT, hash_part], capture_output=True, text=True, check=True
    )
    result = json.loads(done.stdout)
    if expected is None:
        assert result == {"href": None, "open": False, "bad": True}
    else:
        assert result == {"href": expected, "open": True, "bad": False}
