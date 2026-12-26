from app.corrections import tidy_correction, tidy_corrections
from app.schemas import Correction


def make(original: str, corrected: str) -> Correction:
    return Correction(original=original, corrected=corrected, explanation="x", pattern="other")


def test_punctuation_and_capitals_alone_are_not_a_correction() -> None:
    assert (
        tidy_correction(make("it is not required i am fine", "It is not required. I am fine."))
        is None
    )


def test_only_the_changed_words_are_kept() -> None:
    got = tidy_correction(
        make("yesterday i go to the office today", "Yesterday, I went to the office today.")
    )
    assert got is not None
    assert (got.original, got.corrected) == ("go", "went")


def test_a_missing_word_keeps_a_neighbour() -> None:
    got = tidy_correction(make("i went to office", "I went to the office."))
    assert got is not None
    assert got.original == "office" and got.corrected == "the office"


def test_the_spoken_example_has_no_double_punctuation() -> None:
    got = tidy_correction(
        make(
            "you know it is not required I am fine thank you",
            "It is not required. I am fine, thank you.",
        )
    )
    assert got is not None
    assert got.corrected == "It" and got.original == "you know it"
    assert "." not in got.corrected and "," not in got.corrected


def test_list_drops_the_empty_ones() -> None:
    kept = tidy_corrections([make("a b", "A b."), make("he go", "he goes")])
    assert [(c.original, c.corrected) for c in kept] == [("go", "goes")]
