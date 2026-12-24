package io.github.jithinspace.englishtutor.journey

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import io.github.jithinspace.englishtutor.audio.Player
import io.github.jithinspace.englishtutor.audio.Recorder
import io.github.jithinspace.englishtutor.di.AudioBindingsModule
import io.github.jithinspace.englishtutor.testing.FakePlayer
import io.github.jithinspace.englishtutor.testing.FakeRecorder
import java.io.File
import javax.inject.Singleton

/**
 * In a journey test the phone has no microphone and no speaker: a canned recording goes in and no sound comes out. The
 * rest of the app (screens, navigation, view models, network client) is the real one.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [AudioBindingsModule::class])
object FakeAudioModule {
    @Provides
    @Singleton
    fun recorder(): Recorder = FakeRecorder(File(System.getProperty("java.io.tmpdir") ?: "."))

    @Provides
    @Singleton
    fun player(): Player = FakePlayer()
}
