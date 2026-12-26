from app.schemas import SessionSummary


def make(text: str) -> SessionSummary:
    return SessionSummary(summary=text, strengths=[], errors=[], focus_next=[])


def test_only_the_first_three_whole_sentences_are_kept() -> None:
    got = make("You spoke well today. You kept going! I liked your story. Next time, slow down.")
    assert got.summary == "You spoke well today. You kept going! I liked your story."


def test_a_short_summary_is_untouched_and_never_cut_midway() -> None:
    assert make("You did well.").summary == "You did well."
    long = "You explained a clear and real problem about a company car accident and a form."
    assert make(long).summary == long
