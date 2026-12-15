from app.schemas import ErrorPattern, FactUpdate, SessionReview
from app.store import Store


def summary(*patterns: str, updates: list[FactUpdate] | None = None) -> SessionReview:
    return SessionReview(
        summary="ok",
        strengths=[],
        errors=[ErrorPattern(pattern=p, example=f"{p} example", fix="fix") for p in patterns],
        focus_next=["articles"],
        profile_updates=updates or [],
    )


def run_session(store: Store, review: SessionReview, learner_turns: int = 3) -> str:
    session_id = store.create_session()
    for _ in range(learner_turns):
        store.add_turn(session_id, "learner", "I talked about my work today")
    store.end_session(session_id, review)
    return session_id


def test_error_log_counts_sessions_per_pattern(tmp_path):
    store = Store.for_data_dir(tmp_path).for_user(1)
    for patterns in (["articles", "past_tense"], ["articles"]):
        session_id = store.create_session()
        store.add_turn(session_id, "learner", "hello")
        store.end_session(session_id, summary(*patterns))

    counts = {e.pattern: e.count for e in store.top_errors()}
    assert counts == {"articles": 2, "past_tense": 1}
    assert store.top_errors()[0].pattern == "articles"
    assert "Focus for this session: articles" in store.learner_notes()


def test_migrations_are_idempotent(tmp_path):
    Store.for_data_dir(tmp_path).for_user(1)
    store = Store.for_data_dir(tmp_path).for_user(1)  # second start-up must not fail
    assert store.session_state("missing") is None


def fact(action, key, text, category="work"):
    return FactUpdate(action=action, key=key, category=category, fact=text)


def test_facts_are_added_updated_and_removed_without_duplicates(tmp_path):
    store = Store.for_data_dir(tmp_path).for_user(1)
    run_session(store, summary(updates=[fact("add", "job", "Runs a small startup.")]))
    # "add" with a known key updates instead of duplicating.
    run_session(store, summary(updates=[fact("add", "job", "Runs a FOSS services startup.")]))
    facts = store.learner_facts()
    assert [(f.key, f.fact) for f in facts] == [("job", "Runs a FOSS services startup.")]

    run_session(store, summary(updates=[fact("remove", "job", "")]))
    assert store.learner_facts() == []


def test_profile_and_last_summary_are_in_learner_notes(tmp_path):
    store = Store.for_data_dir(tmp_path).for_user(1)
    run_session(
        store,
        summary(updates=[fact("add", "client_call", "Client call on Friday.", "upcoming_events")]),
    )
    notes = store.learner_notes()
    assert "[upcoming_events] Client call on Friday." in notes
    assert "Last session: ok" in notes
    assert "client_call [upcoming_events]: Client call on Friday." in store.known_facts_text()


def test_pattern_is_fixed_after_three_absent_sessions_and_resurfaces(tmp_path):
    store = Store.for_data_dir(tmp_path).for_user(1)
    run_session(store, summary("articles"))
    for _ in range(2):
        run_session(store, summary())
    assert [e.pattern for e in store.top_errors()] == ["articles"]  # absent twice: active

    run_session(store, summary())  # third absent session
    assert store.top_errors() == []
    assert store.fixed_errors() == ["articles"]
    assert "Patterns they have fixed" in store.learner_notes()

    run_session(store, summary("articles"))  # it comes back
    assert [e.pattern for e in store.top_errors()] == ["articles"]
    assert store.fixed_errors() == []


def test_short_sessions_do_not_count_towards_fixing(tmp_path):
    store = Store.for_data_dir(tmp_path).for_user(1)
    run_session(store, summary("articles"))
    for _ in range(5):
        run_session(store, summary(), learner_turns=1)  # too little speech
    assert [e.pattern for e in store.top_errors()] == ["articles"]


def test_fact_keys_are_normalised():
    assert fact("add", "Client-Call ", "x").key == "client_call"
    assert fact("add", "!!!", "x").key == "fact"


def test_focus_titles_are_short_and_always_match_the_focus_areas():
    from app.schemas import SessionSummary

    def summary(**kwargs):
        return SessionSummary(summary="Good.", strengths=[], errors=[], **kwargs)

    cut = summary(focus_next=["a", "b"], focus_titles=["Past tense in stories every time", "x"])
    assert cut.focus_titles == ["Past tense in", "x"]
    # Old summaries saved without titles, or titles for only some areas, are filled in.
    assert summary(focus_next=["Articles before nouns, please"]).focus_titles == [
        "Articles before nouns,"
    ]
    assert summary(focus_next=["One thing"], focus_titles=["A", "B", "C"]).focus_titles == ["A"]
