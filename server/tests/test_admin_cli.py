import io
import os
import re
import subprocess
import sys
from datetime import UTC, datetime
from pathlib import Path

import pytest

from app import auth
from app.admin_cli import connect_link, main
from app.config import Settings
from app.store import Store

from .conftest import TOKEN


@pytest.fixture
def settings(tmp_path):
    return Settings(api_token=TOKEN, data_dir=tmp_path)


def run(settings, *argv):
    out = io.StringIO()
    code = main(list(argv), settings=settings, out=out)
    return code, out.getvalue()


def code_from(output: str) -> str:
    return re.search(r"Invite code \(shown once\): (\S+)", output).group(1)


def redeem(settings, code):
    store = Store.for_data_dir(settings.data_dir)
    return store.redeem_invite(
        auth.hash_invite_code(code), auth.hash_secret(auth.new_token()), "phone", datetime.now(UTC)
    )


def test_invite_makes_a_person_and_a_code_that_works_once(settings):
    status, output = run(settings, "invite", "Asha")
    assert status == 0
    result = redeem(settings, code_from(output))
    assert result.status == "ok" and result.display_name == "Asha"
    assert redeem(settings, code_from(output)).status == "invalid"


def test_invite_prints_a_link_and_a_qr_code_when_it_knows_the_server(settings):
    _, output = run(settings, "invite", "Asha", "--server", "https://tutor.example.org/")
    code = code_from(output)
    assert f"englishtutor://connect?server=https%3A%2F%2Ftutor.example.org&code={code}" in output
    assert "█" in output or "▀" in output or "▄" in output  # the QR code itself


def test_invite_without_a_server_says_how_to_get_a_qr_code(settings):
    _, output = run(settings, "invite", "Asha")
    assert "--server" in output and "▀" not in output


def test_invite_uses_public_url_from_the_settings(tmp_path):
    settings = Settings(api_token=TOKEN, data_dir=tmp_path, public_url="https://t.example.org")
    _, output = run(settings, "invite", "Asha")
    assert "https%3A%2F%2Ft.example.org" in output


def test_the_link_encodes_its_parts():
    link = connect_link("https://a.example/x?y=1", "ABCD-EFGH")
    assert (
        link == "englishtutor://connect?server=https%3A%2F%2Fa.example%2Fx%3Fy%3D1&code=ABCD-EFGH"
    )


def test_a_code_for_another_phone_of_the_same_person(settings):
    _, first = run(settings, "invite", "Asha")
    user = int(re.search(r"User (\d+)\.", first).group(1))
    status, second = run(settings, "invite", "--user", str(user))
    assert status == 0 and redeem(settings, code_from(second)).user_id == user
    assert run(settings, "invite", "--user", "99")[0] == 1


def test_invite_days_follow_the_setting_and_the_option(tmp_path):
    settings = Settings(api_token=TOKEN, data_dir=tmp_path, invite_days=3)
    _, output = run(settings, "invite", "Asha")
    assert "Valid until" in output
    store = Store.for_data_dir(tmp_path)
    assert run(settings, "invite", "Ben", "--days", "1")[0] == 0
    assert len(store.list_users()) == 3  # the owner and two new people


def test_list_shows_people_phones_and_status(settings):
    run(settings, "invite", "Asha")
    _, output = run(settings, "list")
    assert "Owner" in output and "Asha" in output and "yes" in output and "active" in output


def test_disable_and_enable(settings):
    run(settings, "invite", "Asha")
    assert run(settings, "disable", "2")[0] == 0
    assert "disabled" in run(settings, "list")[1]
    assert run(settings, "disable", "2", "--enable")[0] == 0
    assert "disabled" not in run(settings, "list")[1]
    assert run(settings, "disable", "99")[0] == 1


def test_make_admin_and_remove(settings):
    run(settings, "invite", "Asha")
    assert run(settings, "make-admin", "2")[0] == 0
    assert Store.for_data_dir(settings.data_dir).list_users()[1].is_admin
    run(settings, "make-admin", "2", "--remove")
    assert not Store.for_data_dir(settings.data_dir).list_users()[1].is_admin
    assert run(settings, "make-admin", "99")[0] == 1


def test_usage_lists_everyone_even_without_turns(settings):
    run(settings, "invite", "Asha")
    status, output = run(settings, "usage", "--days", "7")
    assert status == 0 and "Last 7 days" in output
    assert "Owner" in output and "Asha" in output


def test_nothing_secret_is_in_list_or_usage(settings):
    _, invite = run(settings, "invite", "Asha")
    code = code_from(invite)
    for command in ("list", "usage"):
        output = run(settings, command)[1]
        assert (
            code not in output and TOKEN not in output and auth.hash_invite_code(code) not in output
        )


def test_it_runs_as_python_dash_m(tmp_path):
    env = {**os.environ, "API_TOKEN": TOKEN, "DATA_DIR": str(tmp_path)}
    result = subprocess.run(
        [sys.executable, "-m", "app.admin", "list"],
        cwd=Path(__file__).resolve().parent.parent,
        env=env,
        capture_output=True,
        text=True,
        timeout=60,
    )
    assert result.returncode == 0, result.stderr
    assert "Owner" in result.stdout


def test_invite_refuses_a_name_with_digits_like_the_admin_page(settings):
    status, output = run(settings, "invite", "Asha 2")
    assert status == 2 and "code" not in output.lower()
