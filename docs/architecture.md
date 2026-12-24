# Architecture

## MVP: one turn at a time

The first version is deliberately simple: the app records one spoken turn,
sends it to the server over HTTPS, and plays back the answer.

1. **Capture (Android):** hold to talk, record 16 kHz mono WAV with `AudioRecord`.
2. **Ears (server):** faster-whisper turns the audio into a transcript. The raw
   WAV is kept so pronunciation and prosody analysis can be added later without
   relying on an auto-corrected transcript.
3. **Brain (Claude API):** gets the transcript, the session so far and the
   learner's memory. Returns a conversational reply plus at most two light
   corrections as structured data.
4. **Voice (server):** Kokoro-FastAPI speaks the reply.
5. **Memory (SQLite):** sessions, turns, corrections and an error log with
   counts per pattern. At the end of a session the tutor writes a summary.

**Coaching (in session):** every learner turn is rated from its raw
transcript (word count, fillers, restarts → clear, short or unclear). A short
coaching note tells Claude to go deeper after clear answers, to simplify after
two weak answers in a row, and to steer towards the learner's top error
patterns. The note travels as a mid-conversation system message, so the
cached prompt prefix stays valid. The session summary reports the learner's
share of words spoken.

**Memory (across sessions):** at the end of a session Claude returns the
summary and profile updates (durable facts about work, goals, people,
upcoming events, interests and hard situations), stored by key so facts are
updated rather than duplicated. Error patterns absent for three sessions are
marked fixed and come back if they return. The next session opens with a
personal greeting built from the profile, the active patterns and the last
summary.

Why turn-based first: it matches the MVP in the design doc, keeps every turn's
raw audio for analysis, and is easy to test end to end. Streaming comes later.

## Session time limits (issue 188)

A session started with a length gets one 5-minute extension (`POST /sessions/{id}/extend`, only
when the time is up). Turns are refused with 409 `session_too_long` at three times the chosen
length; the app treats that as "go to the summary", not as an error, and `/end` still works. The
limit counts wall-clock time since the start, including time the phone spent in the background:
that is intended, so a forgotten session ends.

## Which skill Lily puts first (issue 253)

There is no fixed order for a learner. `app/priority.py` gives each area (grammar, words, real
conversations) a need score from 0 (strong or improving) to 3 (weak, not improving) from the
last talks: mistake patterns seen in the last 3 talks, how many of the 3 daily words were said in
7 days, and situation talks in 14 days. The highest need leads the plan and sets the focus; a tie
keeps the current lead. The lead changes only when another area leads by at least 1 in two talks
in a row, or still leads after 7 days. With fewer than 3 finished talks the old order stays.
An unfinished activity, a long gap and what the learner pinned by talking stay above the scores.
The reason is one plain sentence made by the server (never Claude, never learner text): it is
`reason` in `GET /plan`, and is said once as the plan's change note. The scores are kept as
numbers in `learning_plans.priority_json`, in the export and the erase.

## Practice of a repeated mistake (issue 202)

Not a screen: Lily brings it into the talk. A pattern that came up in at least 3 talks
(`error_log.count`, counted once per talk) and is still active becomes a plan step of kind
`mistake_practice` ("Practise past tense"; the step keeps the pattern key). When the learner says
yes to it (a tap, or a spoken yes), the session gets a practice state (`sessions.practice_json`).
At the first practice turn the server asks Claude once for 2 sentences (gentle strictness) or 3,
each holding exactly that mistake, made for the pattern and never copied from the learner; if that
fails, the practice is dropped and the talk goes on. While it runs, the coaching note is replaced
by the practice note (sentences are quoted data) and the tutor returns a fixed
`practice_result`: `correct`, `still_wrong`, `unclear` or `stop`. The server owns the count: a
wrong answer gets the right form once and one more try, a second miss moves on, `unclear` changes
nothing, `stop` ends it. At the end Lily says how many were right in one sentence. Counts per
pattern (right first, right second, missed) are kept in `practice_results`, shown to Lily as
evidence, exported and erased with the person. Practice never marks a mistake fixed: that rule
(`FIXED_AFTER_SESSIONS` clean talks) is unchanged. Once per talk; the time-up goodbye wins over a
running practice.

## Roadmap

1. Repository scaffold.
2. Server voice loop: sessions, turns, end-of-session summary, error log.
3. Android client with hold-to-talk; APK built by GitHub Actions on tags.
4. Proactive coaching: follow-up questions and topic changes based on how
   clear the learner's answers are; memory carried between sessions.
5. Streaming voice with Pipecat and pipecat-client-android, after a spike.
6. Analysis: WhisperX timestamps for fillers and pauses; pronunciation scores.
