"""What Lilibo keeps: one list, and a test that fails when stored data is not in it (#261)."""

import re

from fastapi.testclient import TestClient

from app import keeps
from app.config import Settings
from app.db import Base, TurnRow
from app.main import create_app

from .conftest import TOKEN
from .test_accounts import signed_in

IDS = {k.id for k in keeps.KEEPS}


def test_there_are_ten_things_each_with_plain_words_and_who_sees():
    assert len(keeps.KEEPS) == 10 and len(IDS) == 10
    for k in keeps.KEEPS:
        assert k.title and k.text and k.sees in ("you", "operator")
        assert "." in k.text or k.text.endswith(")"), k.id
    assert "Anthropic's Claude" in " ".join(k.text for k in keeps.KEEPS)
    assert len(keeps.WHO_SEES) == 3 and "within 35 days" in keeps.always(14)
    assert "all backups within 45 days" in keeps.always(24)  # the setting plus the host snapshots


def test_every_stored_table_is_classified_so_new_data_cannot_hide():
    tables = set(Base.metadata.tables)
    assert tables - set(keeps.TABLE_KINDS) == set(), "a table is not in keeps.TABLE_KINDS"
    assert set(keeps.TABLE_KINDS) - tables == set(), "keeps.TABLE_KINDS names a table that is gone"
    for table, kind in keeps.TABLE_KINDS.items():
        assert kind in IDS | {"internal"}, (table, kind)
    shown = (
        set(keeps.TABLE_KINDS.values())
        | set(keeps.TURN_COLUMN_KINDS.values())
        | keeps.KINDS_WITHOUT_TABLE
    )
    assert IDS - shown == set(), "a listed kind has no data behind it and is not declared"


def test_every_column_of_the_turns_is_classified():
    columns = {c.name for c in TurnRow.__table__.columns}
    assert columns - set(keeps.TURN_COLUMN_KINDS) == set(), "a turns column is not classified"
    assert set(keeps.TURN_COLUMN_KINDS) - columns == set()
    assert {k for k in keeps.TURN_COLUMN_KINDS.values()} <= IDS | {"internal"}
    assert {"voice", "speak", "text"} <= set(keeps.TURN_COLUMN_KINDS.values())


def test_what_the_operator_sees_never_lists_what_you_say(tmp_path, fakes):
    operator = " ".join(k.text for k in keeps.KEEPS if k.sees == "operator")
    assert "what you say" not in operator.lower()
    assert all(k.sees == "you" for k in keeps.KEEPS if k.id in ("voice", "text", "wording"))


def test_the_list_is_served_to_signed_in_learners_with_the_notice_version(tmp_path, fakes):
    transcriber, tutor, speaker = fakes
    app = create_app(
        Settings(api_token=TOKEN, data_dir=tmp_path),
        transcriber=transcriber,
        tutor=tutor,
        speaker=speaker,
    )
    with TestClient(app):
        _, client, _ = signed_in(app, "Asha")
        body = client.get("/me/keeps").json()
        assert body["version"] == 3 and [i["id"] for i in body["items"]] == [
            k.id for k in keeps.KEEPS
        ]
        assert len(body["who_sees"]) == 3 and "all backups within 35 days" in body["always"]
        assert TestClient(app).get("/me/keeps").status_code == 401
        placeholders = set(re.findall(r"\{(\w+)\}", str(body)))
        assert placeholders == {"tutor"}  # the app fills in the tutor's name


def test_the_backup_days_in_the_notice_follow_the_setting(tmp_path, fakes):
    transcriber, tutor, speaker = fakes
    app = create_app(
        Settings(api_token=TOKEN, data_dir=tmp_path, backup_keep_days=30),
        transcriber=transcriber,
        tutor=tutor,
        speaker=speaker,
    )
    with TestClient(app):
        _, client, _ = signed_in(app, "Asha")
        assert "all backups within 51 days" in client.get("/me/keeps").json()["always"]
