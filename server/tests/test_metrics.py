from datetime import UTC, datetime, timedelta
from zoneinfo import ZoneInfo

from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app
from app.metrics import Sample, percentile, summarize
from app.tutor import TutorUnavailable

from .conftest import TOKEN, make_wav

UTC_NOW = datetime(2026, 12, 13, 12, 0, tzinfo=UTC)
TZ = ZoneInfo("Asia/Kolkata")


def new_session(client) -> str:
    return client.post("/sessions").json()["session_id"]


def performance(client, **params):
    response = client.get("/metrics/performance", params=params)
    assert response.status_code == 200
    return response.json()


def samples(client):
    return client.app.state.store.for_user(1).metric_samples(datetime(2000, 1, 1))


def audio_turn(client, session_id, **headers):
    return client.post(
        f"/sessions/{session_id}/turns",
        files={"audio": ("a.wav", make_wav(), "audio/wav")},
        headers=headers,
    )


def test_performance_needs_the_token(client):
    assert (
        client.get("/metrics/performance", headers={"Authorization": "Bearer nope"}).status_code
        == 401
    )


def test_an_audio_turn_stores_its_timings_tokens_and_client_info(client):
    sid = new_session(client)
    assert (
        audio_turn(
            client, sid, **{"X-App-Version": "0.1.0", "X-Network-Type": "cellular"}
        ).status_code
        == 200
    )
    [row] = samples(client)
    assert row.session_id == sid
    assert row.upload_bytes == len(make_wav())
    assert row.upload_ms is not None and row.stt_ms is not None
    assert row.tutor_ms is not None and row.tts_ms is not None and row.total_ms is not None
    assert (row.input_tokens, row.cache_read_tokens, row.output_tokens) == (120, 900, 35)
    assert row.error_stage is None
    assert (row.app_version, row.network) == ("0.1.0", "cellular")


def test_client_info_is_trimmed_and_optional(client):
    sid = new_session(client)
    audio_turn(client, sid, **{"X-App-Version": "x" * 200})
    [row] = samples(client)
    assert row.app_version == "x" * 32
    assert row.network is None


def test_a_streamed_turn_stores_the_time_to_first_audio(client):
    sid = new_session(client)
    response = client.post(f"/sessions/{sid}/turns/stream", data={"text": "Hello"})
    assert response.status_code == 200
    [row] = samples(client)
    assert row.first_audio_ms is not None and row.total_ms is not None
    assert row.upload_bytes is None  # typed text


def test_failed_stages_are_recorded_with_the_status(client, fakes):
    transcriber, tutor, speaker = fakes
    sid = new_session(client)
    transcriber.fail = True
    assert audio_turn(client, sid).status_code == 503
    transcriber.fail = False
    tutor.error = TutorUnavailable("down")
    assert audio_turn(client, sid).status_code == 503
    tutor.error = None
    speaker.fail = True
    assert audio_turn(client, sid).status_code == 200
    assert [(r.error_stage, r.upload_bytes is not None) for r in samples(client)] == [
        ("stt", True),
        ("tutor", True),
        ("tts", True),
    ]


def test_a_failure_to_store_metrics_never_fails_the_turn(client, monkeypatch):
    def broken(_recorder):
        raise RuntimeError("disk full")

    monkeypatch.setattr(client.app.state.store, "add_turn_metric", broken)
    sid = new_session(client)
    assert audio_turn(client, sid).status_code == 200


def test_the_endpoint_summarises_and_splits_by_session(client):
    first, second = new_session(client), new_session(client)
    audio_turn(client, first)
    audio_turn(client, first)
    audio_turn(client, second)
    body = performance(client)
    week, month = body["windows"]
    assert (week["days"], month["days"]) == (7, 30)
    assert week["turns"] == 3 and week["errors"] == 0 and week["error_rate"] == 0.0
    assert week["tokens"] == {"input": 120.0, "cache_read": 900.0, "output": 35.0}
    assert week["stages"]["stt_ms"]["n"] == 3
    assert len(week["per_day"]) == 1 and week["per_day"][0]["turns"] == 3
    assert {s["session_id"]: s["turns"] for s in body["sessions"]} == {first: 2, second: 1}
    only = performance(client, session_id=second)
    assert only["windows"][0]["turns"] == 1 and len(only["sessions"]) == 1


def test_old_metrics_are_pruned_when_the_server_starts(tmp_path):
    settings = Settings(api_token=TOKEN, data_dir=tmp_path, metrics_retention_days=30)
    with TestClient(create_app(settings), headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        store = c.app.state.store.for_user(1)
    from app.db import TurnMetricRow, utcnow

    with store._db() as db, db.begin():
        db.add(
            TurnMetricRow(
                user_id=1,
                session_id="old",
                input_kind="text",
                streamed=False,
                created_at=utcnow() - timedelta(days=31),
            )
        )
        db.add(TurnMetricRow(user_id=1, session_id="new", input_kind="text", streamed=False))
    assert store.prune_metrics(30) == 1  # the old turn row (no Claude call rows here)
    assert [s.session_id for s in store.metric_samples(datetime(2000, 1, 1))] == ["new"]


# --- Pure summary ---------------------------------------------------------------


def sample(days_ago=0, total=1000, session="s", error=None, upload=100):
    return Sample(
        created_at=UTC_NOW - timedelta(days=days_ago),
        session_id=session,
        upload_bytes=1000,
        upload_ms=upload,
        stt_ms=200,
        tutor_ms=500,
        tts_ms=300,
        first_audio_ms=None,
        first_sound_ms=None,
        total_ms=total,
        input_tokens=10,
        cache_read_tokens=0,
        output_tokens=5,
        error_stage=error,
        error_name=None,
        app_version=None,
        network=None,
    )


def test_percentile_is_nearest_rank():
    assert percentile([], 0.95) is None
    assert percentile([5], 0.95) == 5
    assert percentile(list(range(1, 101)), 0.95) == 95
    assert percentile([300, 100, 200], 0.5) == 200


def test_windows_cut_by_day_and_errors_stay_out_of_latency():
    rows = [sample(0, 1000), sample(1, 3000), sample(3, 2000, error="tutor"), sample(10, 9000)]
    week, month = summarize(rows, UTC_NOW, TZ).windows
    assert (week.turns, week.errors, week.error_rate) == (3, 1, 0.333)
    assert (week.total.median_ms, week.total.p95_ms) == (2000, 3000)
    assert (month.turns, month.errors) == (4, 1)
    assert month.total.p95_ms == 9000


def test_slow_sessions_come_first():
    rows = [sample(total=900, session="fast"), sample(total=8000, session="slow", upload=4000)]
    result = summarize(rows, UTC_NOW, TZ)
    assert [s.session_id for s in result.sessions] == ["slow", "fast"]
    assert result.sessions[0].upload.median_ms == 4000


def test_no_turns_gives_empty_numbers_not_errors():
    week, _ = summarize([], UTC_NOW, TZ).windows
    assert week.turns == 0 and week.error_rate is None and week.total.median_ms is None


def test_unexpected_exceptions_are_recorded_as_500s(tmp_path, fakes):
    transcriber, tutor, speaker = fakes
    settings = Settings(api_token=TOKEN, data_dir=tmp_path)
    app = create_app(settings, transcriber=transcriber, tutor=tutor, speaker=speaker)
    headers = {"Authorization": f"Bearer {TOKEN}"}
    with TestClient(app, headers=headers, raise_server_exceptions=False) as client:
        sid = client.post("/sessions").json()["session_id"]
        tutor.error = ZeroDivisionError("a bug")
        assert client.post(f"/sessions/{sid}/turns", data={"text": "Hi"}).status_code == 500
        [row] = client.app.state.store.for_user(1).metric_samples(datetime(2000, 1, 1))
        body = client.get("/metrics/performance").json()
    assert (row.error_stage, row.error_name) == ("tutor", "internal_error")
    assert body["windows"][0]["errors_by_name"] == {"internal_error": 1}


def test_failures_are_counted_by_the_code_the_app_sees(client, fakes):
    _, tutor, _ = fakes
    sid = new_session(client)
    tutor.error = TutorUnavailable("slow", "tutor_timeout")
    for _ in range(2):
        client.post(f"/sessions/{sid}/turns", data={"text": "Hi"})
    tutor.error = None
    client.post(f"/sessions/{sid}/turns", data={"text": "Hi"})
    week = performance(client)["windows"][0]
    assert week["errors_by_name"] == {"tutor_timeout": 2}
    assert week["turns"] == 3 and week["error_rate"] == 0.667  # attempts, not distinct turns


def test_old_metrics_are_pruned_every_day_not_only_at_start(tmp_path, monkeypatch):
    import asyncio

    from app import main as main_module
    from app.store import Store

    store = Store.for_data_dir(tmp_path).for_user(1)
    pruned: list[int] = []
    monkeypatch.setattr(store, "prune_metrics", lambda days: pruned.append(days) or 0)
    sleeps: list[float] = []

    async def fake_sleep(seconds: float) -> None:
        sleeps.append(seconds)
        if len(sleeps) == 2:
            raise asyncio.CancelledError

    monkeypatch.setattr(main_module.asyncio, "sleep", fake_sleep)
    try:
        asyncio.run(main_module.prune_metrics_daily(store, 30))
    except asyncio.CancelledError:
        pass
    assert pruned == [30, 30] and sleeps == [86400, 86400]
