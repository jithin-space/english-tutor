package io.github.jithinspace.englishtutor.journey

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import io.github.jithinspace.englishtutor.data.settings.TokenCipher
import io.github.jithinspace.englishtutor.di.SecurityBindingsModule
import io.github.jithinspace.englishtutor.testing.FakeTokenCipher
import javax.inject.Singleton

/** The phone's key store does not exist on the test machine, so the token is "encrypted" by a plain fake. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [SecurityBindingsModule::class])
object FakeSecurityModule {
    @Provides
    @Singleton
    fun tokenCipher(): TokenCipher = FakeTokenCipher()
}
