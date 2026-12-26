"""Names for the kinds of mistake, shared by the admin page and the Progress page."""

LABELS = {
    "articles": "Articles",
    "past_tense": "Past tense",
    "other_tenses": "Other tenses",
    "subject_verb_agreement": "Verb agreement",
    "question_word_order": "Question word order",
    "word_order": "Word order",
    "word_choice": "Word choice",
    "prepositions": "Prepositions",
    "plurals_and_countability": "Plurals",
    "pronouns": "Pronouns",
    "missing_words": "Missing words",
    "pronunciation": "Pronunciation",
    "other": "Other mistakes",
}


def label(pattern: str) -> str:
    return LABELS.get(pattern) or pattern.replace("_", " ").strip().capitalize() or "Other mistakes"


def is_named(pattern: str) -> bool:
    """True for a mistake with a real name. The catch-all "other", and anything this version
    does not know, is not a lesson: it must not become a plan step, a practice or a title."""
    return pattern in LABELS and pattern != "other"
