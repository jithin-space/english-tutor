package io.github.jithinspace.englishtutor.spike

import ai.pipecat.client.PipecatClient
import ai.pipecat.client.PipecatClientOptions
import ai.pipecat.client.PipecatEventCallbacks
import ai.pipecat.client.small_webrtc_transport.SmallWebRTCTransport
import ai.pipecat.client.small_webrtc_transport.SmallWebRTCTransportConnectParams
import ai.pipecat.client.types.APIRequest
import ai.pipecat.client.types.Transcript
import ai.pipecat.client.types.Value
import android.content.Context
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * THROWAWAY spike for issue #7: checks that pipecat-client-android's SmallWebRTC transport builds
 * with our Kotlin, Compose and Hilt setup, and shows how hold-to-talk and events would map to
 * coroutines and Flow. Not wired into the app and not meant to be merged.
 */
class StreamingSpike(
    private val context: Context,
    private val offerUrl: String,
    private val token: String,
) {
    sealed interface Event {
        data class UserTranscript(
            val text: String,
            val final: Boolean,
        ) : Event

        data class BotText(
            val text: String,
        ) : Event

        data object BotStartedSpeaking : Event

        data class Error(
            val message: String,
        ) : Event
    }

    private var client: PipecatClient<SmallWebRTCTransport, SmallWebRTCTransportConnectParams>? = null

    /** Connects and streams events until the collector stops. The mic starts muted (hold-to-talk). */
    fun connect(): Flow<Event> =
        callbackFlow {
            val callbacks =
                object : PipecatEventCallbacks() {
                    override fun onBackendError(message: String) {
                        trySend(Event.Error(message))
                    }

                    override fun onUserTranscript(data: Transcript) {
                        trySend(Event.UserTranscript(data.text, data.final))
                    }

                    override fun onBotTranscript(text: String) {
                        trySend(Event.BotText(text))
                    }

                    override fun onBotStartedSpeaking() {
                        trySend(Event.BotStartedSpeaking)
                    }
                }
            val pipecat =
                PipecatClient(
                    SmallWebRTCTransport(context),
                    PipecatClientOptions(callbacks = callbacks, enableMic = false),
                )
            client = pipecat
            pipecat
                .connect(
                    SmallWebRTCTransportConnectParams(
                        webrtcRequestParams =
                            APIRequest(
                                endpoint = offerUrl,
                                requestData = Value.Null,
                                headers = mapOf("Authorization" to "Bearer $token"),
                            ),
                    ),
                ).await()
            awaitClose {
                pipecat.disconnect()
                pipecat.release()
                client = null
            }
        }

    /** Hold-to-talk: the server ends the user's turn when the mic is released (external turn strategy). */
    suspend fun setTalking(talking: Boolean) {
        client?.enableMic(talking)?.await()
        client?.sendClientMessage(if (talking) "talk-pressed" else "talk-released")?.await()
    }
}
