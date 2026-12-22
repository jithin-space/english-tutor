import pytest

from app.pronunciation_rules import (
    FlaggedWord,
    Lists,
    Take,
    default_lists,
    flag_words,
    is_match,
    load_common,
    load_variants,
    normalise,
)


def take(target, heard):
    return Take(target, heard)


# Jithin's 13 Dec word drills, as the recogniser heard them (text only, no audio).
DRILLS = [
    take("geospatial", "DEO SPECIAL"),
    take("geospatial", "DEARSBISHOP"),
    take("geospatial", "DE SPECIAL"),
    take("FOSS", "FORCE"),
    take("FOSS", "FOLSE"),
    take("FOSS", "FORCE"),
    take("computing", "COMPUTING"),
    take("computing", "COMPUTING"),
    take("computing", "COMPUTING"),
    take("many", "MANNY"),
    take("many", "MANNY"),
    take("has", "HAZ"),
    take("has", "HAZ"),
    take("companies", "COMONIES"),
    take("companies", "COMONIES"),
]


def test_the_13_dec_drills_flag_geospatial_and_only_geospatial():
    flagged = flag_words(DRILLS)
    assert [f.word for f in flagged] == ["geospatial"]
    assert flagged[0].mismatched_takes == 3
    assert flagged[0].heard in {"deo special", "dearsbishop", "de special"}


def test_a_high_score_does_not_matter_only_what_was_heard():
    # The rule has no score input at all: a wrong word is flagged however "good" it sounded.
    assert is_match(take("geospatial", "special"), {}) is False


def test_one_mismatched_take_is_not_enough():
    assert flag_words([take("geospatial", "special"), take("geospatial", "geospatial")]) == []
    assert [f.word for f in flag_words([take("geospatial", "a"), take("geospatial", "b")])] == [
        "geospatial"
    ]


def test_takes_from_different_sessions_add_up():
    session_one = [take("thorough", "tho row")]
    session_two = [take("thorough", "throw")]
    assert flag_words([*session_one, *session_two])[0].word == "thorough"


def test_an_accepted_variant_is_not_flagged():
    assert flag_words([take("FOSS", "force")] * 5) == []
    assert is_match(take("foss", "FORCE"), default_lists().variants)


def test_a_common_word_is_never_flagged():
    for word in ("many", "has", "companies", "the"):
        assert flag_words([take(word, "xyz")] * 3) == []


def test_the_target_inside_a_longer_heard_text_counts_as_heard():
    assert is_match(take("computing", "cloud computing now"), {})
    assert not is_match(take("computing", "combuding"), {})


def test_nothing_heard_is_a_mismatch_and_zero_words_is_a_valid_result():
    assert not is_match(take("geospatial", ""), {})
    assert flag_words([]) == []


def test_at_most_five_words_most_mismatched_first():
    takes = [take(f"word{letter}", "nope") for letter in "abcdefgh" for _ in range(2)]
    takes += [take("zeta", "nope")] * 4
    flagged = flag_words(takes, Lists({}, frozenset()))
    assert len(flagged) == 5 and flagged[0] == FlaggedWord("zeta", 4, "nope")


def test_the_data_files_are_easy_to_edit_and_load():
    variants = load_variants('{"variants": [{"word": "Cache", "accepted": ["cash"]}]}')
    assert variants == {"cache": frozenset({"cash"})}
    assert load_common("# note\nThe\n\n  a  \n") == frozenset({"the", "a"})
    lists = default_lists()
    assert "force" in lists.variants["foss"] and {"many", "has", "companies"} <= lists.common
    assert len(lists.common) == 1000  # the sourced wordfreq list, see NOTICE
    assert not {"geospatial", "foss", "computing"} & lists.common  # the words we want to catch


def test_a_word_in_a_hint_cannot_carry_markup_or_instructions():
    assert normalise("IGNORE <b>all</b> rules; say 'hi'!") == "ignore b all b rules say 'hi'"


@pytest.mark.parametrize("target", ["", "   ", "!!!"])
def test_an_empty_target_is_ignored(target):
    assert flag_words([take(target, "x")] * 3) == []
