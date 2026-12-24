# Test server for the journey test

`server/scripts/e2e_server.py` starts the real app with the test fakes for speech and the model
(`FakeTranscriber`, `FakeTutor`, `FakeSpeaker` from `server/tests/conftest.py`), a temporary
database and one new invite code. It prints `BASE_URL=` and `INVITE_CODE=` and runs until
stopped; the database is deleted on exit.

    cd server && python scripts/e2e_server.py --host 0.0.0.0 --port 8099 \
        --seed 1 --public-url http://10.0.2.2:8099

`--seed` picks the learner's fake sentence, so a run is repeatable. Consent is required, as on
the real server. The code works once. Never run it with real data.
Run it only on a developer machine or in CI, never on the Google server. The owner token is made fresh each run and is not printed.
