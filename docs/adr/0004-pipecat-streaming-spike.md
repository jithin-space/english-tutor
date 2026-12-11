# 0004. Streaming voice with pipecat-client-android: adopt later

- Status: proposed
- Date: 2026-12-11

## Context

ADR 0001 chose turn-based HTTP for the MVP and left streaming with Pipecat for
later, after a spike (issue #7). The spike asks five questions: does the client
fit our app and licence, which transport works self-hosted, how fast is it, can
we keep the raw learner audio, and can hold-to-talk and long thinking pauses
still work.

What was checked: the published artefacts on Maven Central
(`ai.pipecat:client` and `ai.pipecat:small-webrtc-transport` 1.3.0: POM, Gradle
module metadata, AAR manifest and bytecode), the Pipecat client and server
documentation, and a throwaway prototype screen built by our Android CI on the
spike PR (removed again before merge). Latency could not be measured: this needs
the phone, the laptop server and a Pipecat bot on it (see "Still to measure").

## Findings

1. **Fit and licence.** Both libraries are BSD 2-Clause (the bundled libwebrtc has
   its own permissive licence file), compatible with our AGPL-3.0-or-later.
   `minSdk` 24 (ours is 26). Version 1.3.0 is built with Kotlin 2.3.10 and needs
   `androidx.core` 1.17 (compileSdk 36); it also brings Ktor 2.3 next to our OkHttp. The API is callback-based
   (`PipecatEventCallbacks`) with its own `Future` type, so it needs a thin
   adapter to Flow and coroutines to match our conventions.
2. **Transport.** SmallWebRTC is the only option that is free and fully
   self-hosted: the phone posts an SDP offer to an HTTP endpoint on our server
   (for example `/api/offer`) and media then flows peer to peer. Daily needs a
   paid account; LiveKit needs its own server; Pipecat advises against
   WebSocket for voice from a client. Over Tailscale the phone and laptop reach
   each other directly, so no TURN server is needed today. On a public VPS a
   STUN server (and possibly TURN for some mobile networks) would be needed.
3. **Build and APK size.** The prototype built in our CI with our Kotlin, Hilt and
   Compose setup once compileSdk went from 35 to 36 (the client's `androidx.core`
   1.17 requires it). The transport bundles libwebrtc for four ABIs (about 11.6 MB
   uncompressed for arm64-v8a alone, 46 MB for all four). Measured on the CI debug
   APK: 11.8 MB without it and 36.1 MB with it, so about +24 MB. We would need ABI
   splits or an App Bundle to keep the download reasonable.
4. **Raw audio.** The transport opens the microphone through WebRTC's
   `JavaAudioDeviceModule` with its defaults: the VOICE_COMMUNICATION source,
   hardware echo cancellation and noise suppression, plus WebRTC's own audio
   processing, then Opus encoding. Our MVP records `VOICE_RECOGNITION` PCM WAV on
   purpose, so pronunciation analysis gets a clean signal (ADR 0002). With
   Pipecat, the server can still save the learner's audio with
   `AudioBufferProcessor` (`on_track_audio_data` keeps pauses;
   `on_user_turn_audio` removes them), but it is the processed, decoded Opus
   signal. Changing the device module means patching the transport.
5. **Hold-to-talk and pauses.** Possible: the client has `enableMic(true/false)`,
   and the server can hand turn-taking to the client with
   `ExternalUserTurnStrategies`, so a long thinking pause doesn't end the turn.
   This needs a small custom server piece that turns a client message ("released")
   into the end of the user's turn.

## Decision

**Adopt later, not now.** Keep the HTTP turn loop for v0.1.0 and daily practice.

Why the trigger is 3 seconds and not the 2 seconds in issue #7: hold-to-talk has
no barge-in and no turn detection to get wrong, and the learner is waiting for a
spoken answer, not interrupting. About 2 seconds is the target to aim for; up to
about 3 seconds is acceptable for practice. Above that, we act.

First, measure the HTTP loop (see "Still to measure"). If it is regularly above
about 3 seconds, try the cheaper step before streaming: start playing the reply
as soon as its first sentence is spoken (a chunked response, or one
text-to-speech request per sentence). Much of the wait is the text-to-speech of
the whole reply, and this needs no WebRTC, no APK 3x the size and no second
pipeline.

Revisit Pipecat streaming only if that is not enough, and we have a plan for the
raw-audio requirement, for example uploading the local clean WAV next to the
stream, or a patched audio device module.

## Consequences

- No new dependencies, no compileSdk or Kotlin bump forced by the client, no APK
  size jump before v0.1.0.
- The server team doesn't have to run a second, Pipecat-based pipeline yet.
- We lose nothing permanent: the findings above are enough to start a real
  integration later.

## Still to measure (needs Jithin's laptop and phone)

- HTTP loop baseline: time from releasing the button to the first tutor audio,
  over 10 turns, split into upload, speech-to-text, Claude and text-to-speech.
  The server logs and a timestamp in the app are enough; no Pipecat needed.
- Pipecat: the same measure with a minimal Pipecat bot (Whisper, Claude, Kokoro)
  behind SmallWebRTC on the laptop, only if the baseline is too slow.
