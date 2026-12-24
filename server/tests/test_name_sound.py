"""Saying the learner's name without sending it to Claude (issues 277, 278)."""

import pytest

from app import names


def put(client, **fields):
    return client.put("/me", json=fields)


def start(client):
    return client.post("/sessions").json()


@pytest.mark.parametrize("good", ["Aanya", "Ah-nya", "Mary Ann", "D'Arcy", "J. R."])
def test_a_name_sound_is_english_letters(good):
    assert names.validate_name_sound(good) == good


@pytest.mark.parametrize("bad", ["", "आन्या", "Aanya2", "Aa😀", "x" * 41, "-"])
def test_a_name_sound_with_other_scripts_or_symbols_is_refused(bad):
    with pytest.raises(ValueError, match="English letters"):
        names.validate_name_sound(bad)


def test_the_voice_gets_the_sound_then_a_latin_name_and_otherwise_nothing():
    assert names.spoken_name("आन्या", "Aanya") == "Aanya"
    assert names.spoken_name("Zoë", None) is None  # accents damage the phonemes: ask for a sound
    assert names.spoken_name("Asha", None) == "Asha"
    assert names.spoken_name("आन्या", None) is None
    assert names.spoken_name("", None) is None


def test_the_name_goes_in_front_of_the_opening_line():
    assert names.greet_by_name("Welcome back! How was it?", "Asha Rao") == (
        "Hi Asha! Welcome back! How was it?"
    )
    assert names.greet_by_name("Hi, I'm Lily! Good to hear.", "Asha") == (
        "Hi Asha, I'm Lily! Good to hear."
    )
    assert names.greet_by_name("Hello there.", None) == "Hello there."


def test_the_sound_is_saved_cleared_and_checked(client):
    assert put(client, display_name="आन्या", name_sound="Aanya").json()["name_sound"] == "Aanya"
    r = put(client, name_sound="आन्या")
    assert r.status_code == 422
    assert client.get("/me").json()["name_sound"] == "Aanya"
    assert put(client, goals="x").json()["name_sound"] is None  # left out means cleared
    assert client.get("/me/export").json()["profile"]["name_sound"] is None


def test_the_opening_says_the_name_but_claude_and_the_history_never_see_it(client, fakes):
    _, tutor, speaker = fakes
    put(client, display_name="Asha", tutor_name="Lily")
    plain = start(client)  # no notes yet: the built-in line
    assert plain["greeting"].startswith("Hi Asha, I'm Lily!")
    body = {"topic": "travel", "topic_mode": "free"}
    opening = client.post("/sessions", json=body).json()  # Claude writes this one
    assert opening["greeting"].startswith("Hi Asha! Welcome back")
    assert speaker.spoken[-1] == opening["greeting"]
    assert "Asha" not in tutor.greet_notes
    sid = opening["session_id"]
    client.post(f"/sessions/{sid}/turns", data={"text": "Fine, thanks"})
    history = " ".join(m.text for m in tutor.calls[-1][0])
    assert "Asha" not in history  # the stored line has no name, so the history has none


def test_a_name_we_cannot_say_is_left_out(client, fakes):
    put(client, display_name="आन्या")
    assert not start(client)["greeting"].startswith("Hi आन्या")
    put(client, display_name="आन्या", name_sound="Aanya")
    assert start(client)["greeting"].startswith("Hi Aanya")


def test_speaking_the_name_checks_a_spelling_without_saving_it(client, fakes):
    _, _, speaker = fakes
    put(client, display_name="आन्या")
    r = client.post("/me/name/speak", json={"name_sound": "Ah-nya"})
    assert r.status_code == 200 and r.json()["spoken"] == "Ah-nya" and r.json()["audio_base64"]
    assert speaker.spoken[-1] == "Ah-nya"
    assert client.get("/me").json()["name_sound"] is None
    nothing = client.post("/me/name/speak")
    assert nothing.status_code == 422 and nothing.json()["code"] == "name_not_speakable"
    assert client.post("/me/name/speak", json={"name_sound": "आ"}).status_code == 422


def test_the_screen_shows_their_spelling_and_the_voice_the_sound(client, fakes):
    _, _, speaker = fakes
    put(client, display_name="Anya", name_sound="Ah-nya")
    shown = start(client)["greeting"]
    assert shown.startswith("Hi Anya, ") and speaker.spoken[-1].startswith("Hi Ah-nya, ")
    put(client, display_name="आन्या", name_sound="Aanya")  # another script: show the sound
    assert start(client)["greeting"].startswith("Hi Aanya, ")


def test_a_person_can_try_a_name_only_so_many_times_a_day(client):
    put(client, display_name="Asha")
    codes = [client.post("/me/name/speak").status_code for _ in range(21)]
    assert codes[:20] == [200] * 20 and codes[20] == 429
