from app.schemas import ErrorPattern, SessionSummary
from app.store import Store


def summary(*patterns: str) -> SessionSummary:
    return SessionSummary(
        summary="ok",
        strengths=[],
        errors=[ErrorPattern(pattern=p, example=f"{p} example", fix="fix") for p in patterns],
        focus_next=["articles"],
    )


def test_error_log_counts_sessions_per_pattern(tmp_path):
    store = Store.for_data_dir(tmp_path)
    for patterns in (["articles", "past_tense"], ["articles"]):
        session_id = store.create_session()
        store.add_turn(session_id, "learner", "hello")
        store.end_session(session_id, summary(*patterns))

    counts = {e.pattern: e.count for e in store.top_errors()}
    assert counts == {"articles": 2, "past_tense": 1}
    assert store.top_errors()[0].pattern == "articles"
    assert "Focus for this session: articles" in store.learner_notes()


def test_migrations_are_idempotent(tmp_path):
    Store.for_data_dir(tmp_path)
    store = Store.for_data_dir(tmp_path)  # second start-up must not fail
    assert store.session_state("missing") is None
