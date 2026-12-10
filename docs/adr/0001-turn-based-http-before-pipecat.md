# 0001. Turn-based HTTP before Pipecat streaming

- Status: accepted
- Date: 2026-12-10

## Context

The tutor needs a voice loop between the Android app and the server. Our
open-source survey (Dec 2026) recommends Pipecat for real-time streaming voice,
with pipecat-client-android on the phone. That client is young (about 30 stars)
and untested by us. The design doc's MVP is "record a turn, send it to the
backend", and pronunciation analysis needs each turn's raw audio.

## Decision

The MVP uses one HTTP request per spoken turn: the app records a WAV file,
uploads it, and gets back the transcript, the reply text, the reply audio and
up to two corrections. Speech-to-text, the tutor and text-to-speech sit behind
small interfaces on the server.

## Consequences

- Easy to build, test and debug; no WebRTC or extra servers on the VPS.
- Every turn's raw audio is stored, ready for pronunciation and prosody work.
- Higher latency (a few seconds per turn) and no interruptions mid-reply.
- Revisit after a spike of Pipecat with pipecat-client-android. The server
  interfaces let us reuse speech-to-text and text-to-speech in a Pipecat pipeline.
