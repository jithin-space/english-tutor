from app.coaching import TurnSignals, coaching_note, rate_turn


def test_clear_answer():
    s = rate_turn("Yesterday I went to the office and met my manager about the new project")
    assert s.clarity == "clear"
    assert s.filler_count == 0 and s.restart_count == 0


def test_short_answer_ignores_fillers():
    assert rate_turn("um yes uh fine").clarity == "short"
    assert rate_turn("um yes uh fine").filler_count == 2


def test_fillers_and_restarts_make_it_unclear():
    s = rate_turn("so I I went to um the uh you know the office and we we talked um about it")
    assert s.restart_count >= 2
    assert s.filler_count >= 3
    assert s.clarity == "unclear"


def test_cut_off_word_counts_as_restart():
    assert rate_turn("we wen- we went to the market on a very busy day").restart_count == 1


def sig(clarity):
    return TurnSignals(10, 0, 0, clarity)


def test_note_goes_deeper_after_clear_answer():
    note = coaching_note([sig("clear")], [])
    assert "Go deeper" in note
    assert note.rstrip().endswith("about what they said.")


def test_note_simplifies_after_two_weak_answers():
    note = coaching_note([sig("clear"), sig("short"), sig("unclear")], [])
    assert "two answers in a row" in note


def test_one_weak_answer_only_encourages():
    note = coaching_note([sig("clear"), sig("short")], [])
    assert "two answers in a row" not in note
    assert "Encourage" in note


def test_note_steers_to_focus_patterns_without_drills():
    note = coaching_note([sig("clear")], ["past_tense", "articles"])
    assert "past tense, articles" in note
    assert "Do not announce a drill" in note


def test_phrase_fillers_count_only_at_clause_start():
    fluent = rate_turn("What kind of car do you drive, and what sort of work do you mean")
    assert fluent.filler_count == 0
    assert rate_turn("We met the client, you know, and it went well today").filler_count == 1


def test_valid_doubled_words_are_not_restarts():
    assert rate_turn("He said that that plan had had problems before").restart_count == 0
