import logging
from datetime import UTC, datetime

from fastapi.testclient import TestClient

from app.config import Settings
from app.cost import CallRecord, Prices, summarize, usd
from app.main import create_app

from .conftest import TOKEN

PRICES = Prices(input=2.0, cache_read=0.1, cache_write=2.5, output=10.0)
NOW = datetime(2026, 12, 13, tzinfo=UTC)


def record(call="turn", session="s1", i=1000, cr=0, cw=0, o=100, model="m1"):
    return CallRecord(NOW, session, call, i, cr, cw, o, model)


def test_usd_adds_the_four_token_kinds_at_their_own_price():
    # 1000*2 + 2000*0.1 + 400*2.5 + 100*10 = 4200 per million
    assert usd([record(i=1000, cr=2000, cw=400, o=100)], PRICES) == 0.0042


def test_no_price_means_tokens_only():
    partial = Prices(input=2.0, cache_read=None, cache_write=2.5, output=10.0)
    assert usd([record()], partial) is None
    out = summarize([record(), record("summary")], partial, "m", 30)
    assert out.prices_set is False and out.total.usd is None
    assert out.total.input_tokens == 2000 and out.average_usd_per_session is None


def test_summary_splits_by_call_type_and_session():
    rows = [record("turn"), record("turn"), record("summary", i=3000, o=400), record(session="s2")]
    out = summarize(rows, PRICES, "m", 30)
    assert out.sessions_counted == 2
    assert out.by_call["turn"].calls == 3 and out.by_call["summary"].calls == 1
    assert out.by_call["summary"].usd == 0.01  # 3000*2 + 400*10 = 10000 per million
    first = next(s for s in out.sessions if s.session_id == "s1")
    assert set(first.by_call) == {"turn", "summary"}
    # Only s1 reached its summary, so the average is s1's cost, not the mean over both.
    assert out.ended_sessions_counted == 1
    assert out.average_usd_per_session == first.total.usd
    assert out.models == ["m1"]


def priced_client(tmp_path, fakes):
    settings = Settings(
        api_token=TOKEN,
        data_dir=tmp_path,
        claude_price_input=2.0,
        claude_price_cache_read=0.1,
        claude_price_cache_write=2.5,
        claude_price_output=10.0,
    )
    transcriber, tutor, speaker = fakes
    app = create_app(settings, transcriber=transcriber, tutor=tutor, speaker=speaker)
    return TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"})


def test_endpoint_reports_every_call_type_with_dollars(tmp_path, fakes, caplog):
    with priced_client(tmp_path, fakes) as client, caplog.at_level(logging.INFO, "english_tutor"):
        sid = client.post("/sessions").json()["session_id"]
        for _ in range(2):
            client.post(f"/sessions/{sid}/turns", data={"text": "I go to office"})
        assert client.post(f"/sessions/{sid}/end").status_code == 200
        body = client.get("/metrics/cost").json()
    assert body["prices_set"] is True and body["sessions_counted"] == 1
    assert body["by_call"]["turn"]["calls"] == 2
    assert body["by_call"]["summary"]["calls"] == 1
    # 2 turns (120 in, 900 cached, 35 out) + the summary (3000 in, 400 out)
    assert body["total"]["input_tokens"] == 2 * 120 + 3000
    assert body["total"]["usd"] == round((3240 * 2.0 + 1800 * 0.1 + 470 * 10.0) / 1e6, 4)
    assert body["sessions"][0]["session_id"] == sid
    line = next(m for m in caplog.messages if m.startswith("session_cost"))
    assert f"session={sid}" in line and "usd=0.0" in line
    assert "office" not in line


def test_the_cost_view_can_look_at_one_session_and_needs_the_token(client):
    first = client.post("/sessions").json()["session_id"]
    second = client.post("/sessions").json()["session_id"]
    client.post(f"/sessions/{first}/turns", data={"text": "Hi"})
    client.post(f"/sessions/{second}/turns", data={"text": "Hi"})
    only = client.get("/metrics/cost", params={"session_id": first}).json()
    assert only["sessions_counted"] == 1 and only["total"]["usd"] is None  # no prices set
    assert client.get("/metrics/cost", headers={"Authorization": "Bearer no"}).status_code == 401


def test_a_replayed_turn_adds_no_cost(client, fakes):
    sid = client.post("/sessions").json()["session_id"]
    headers = {"Idempotency-Key": "retry-0123456789"}
    for _ in range(2):
        client.post(f"/sessions/{sid}/turns", data={"text": "Hi"}, headers=headers)
    assert client.get("/metrics/cost").json()["by_call"]["turn"]["calls"] == 1
