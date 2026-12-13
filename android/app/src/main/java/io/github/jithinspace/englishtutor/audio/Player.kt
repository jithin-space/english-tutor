package io.github.jithinspace.englishtutor.audio

import android.content.Context
import android.media.MediaPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jithinspace.englishtutor.data.ReplyAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.resume

interface Player {
    /**
     * Plays the audio and returns when it finishes. Cancelling the coroutine stops playback.
     * [onStarted] is called once, right when the player starts, which is the first sound the learner can hear.
     */
    suspend fun play(
        audio: ReplyAudio,
        onStarted: () -> Unit = {},
    )
}

class MediaPlayerPlayer
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : Player {
        override suspend fun play(
            audio: ReplyAudio,
            onStarted: () -> Unit,
        ) {
            val file = File(context.cacheDir, "reply.${audio.format}")
            withContext(Dispatchers.IO) { file.writeBytes(audio.bytes) }
            val player = MediaPlayer()
            try {
                player.setDataSource(file.path)
                withContext(Dispatchers.IO) { player.prepare() }
                suspendCancellableCoroutine { continuation ->
                    player.setOnCompletionListener { continuation.resume(Unit) }
                    player.setOnErrorListener { _, _, _ ->
                        continuation.resume(Unit)
                        true
                    }
                    player.start()
                    onStarted()
                }
            } catch (_: IOException) {
                // A reply that cannot be played still shows as text.
            } finally {
                player.release()
            }
        }
    }
