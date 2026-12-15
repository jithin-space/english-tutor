package io.github.jithinspace.englishtutor.audio

import java.io.File

/** A compressed copy of a recording, ready to upload. */
class CompressedAudio(
    val file: File,
    val mediaType: String,
)

/** Makes a recording small enough to upload quickly on a slow network. */
interface AudioCompressor {
    /** Returns the compressed copy, or null if it could not be made (the caller then sends the WAV). */
    suspend fun compress(wav: File): CompressedAudio?
}
