package io.github.jithinspace.englishtutor.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.jithinspace.englishtutor.audio.AacCompressor
import io.github.jithinspace.englishtutor.audio.AndroidPoliteness
import io.github.jithinspace.englishtutor.audio.AudioCompressor
import io.github.jithinspace.englishtutor.audio.AudioRecordRecorder
import io.github.jithinspace.englishtutor.audio.MediaPlayerPlayer
import io.github.jithinspace.englishtutor.audio.PageSummaryVoice
import io.github.jithinspace.englishtutor.audio.Player
import io.github.jithinspace.englishtutor.audio.Politeness
import io.github.jithinspace.englishtutor.audio.Recorder
import io.github.jithinspace.englishtutor.audio.SummaryVoice
import io.github.jithinspace.englishtutor.data.AndroidNetworkState
import io.github.jithinspace.englishtutor.data.AndroidRequestInfo
import io.github.jithinspace.englishtutor.data.ConnectionChecker
import io.github.jithinspace.englishtutor.data.DefaultTutorRepository
import io.github.jithinspace.englishtutor.data.NetworkState
import io.github.jithinspace.englishtutor.data.RequestInfo
import io.github.jithinspace.englishtutor.data.StatsConnectionChecker
import io.github.jithinspace.englishtutor.data.TutorRepository
import io.github.jithinspace.englishtutor.data.api.RetrofitTutorApiFactory
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.auth.AccountRepository
import io.github.jithinspace.englishtutor.data.auth.ApiInviteRedeemer
import io.github.jithinspace.englishtutor.data.auth.DefaultAccountRepository
import io.github.jithinspace.englishtutor.data.auth.InviteRedeemer
import io.github.jithinspace.englishtutor.data.consent.ConsentRepository
import io.github.jithinspace.englishtutor.data.consent.DefaultConsentRepository
import io.github.jithinspace.englishtutor.data.feedback.DataStoreFeedbackRepository
import io.github.jithinspace.englishtutor.data.feedback.FeedbackRepository
import io.github.jithinspace.englishtutor.data.focus.DataStoreFocusRepository
import io.github.jithinspace.englishtutor.data.focus.FocusRepository
import io.github.jithinspace.englishtutor.data.guide.GuideAudio
import io.github.jithinspace.englishtutor.data.guide.PageAudio
import io.github.jithinspace.englishtutor.data.guide.ServerGuideAudio
import io.github.jithinspace.englishtutor.data.guide.ServerPageAudio
import io.github.jithinspace.englishtutor.data.profile.DefaultProfileRepository
import io.github.jithinspace.englishtutor.data.profile.NameVoice
import io.github.jithinspace.englishtutor.data.profile.ProfileRepository
import io.github.jithinspace.englishtutor.data.profile.ServerNameVoice
import io.github.jithinspace.englishtutor.data.settings.DataStoreEarlyReplies
import io.github.jithinspace.englishtutor.data.settings.DataStoreLilySpeaks
import io.github.jithinspace.englishtutor.data.settings.DataStoreListenFirst
import io.github.jithinspace.englishtutor.data.settings.DataStoreSessionLength
import io.github.jithinspace.englishtutor.data.settings.DataStoreSettingsRepository
import io.github.jithinspace.englishtutor.data.settings.DataStoreTalkModePreference
import io.github.jithinspace.englishtutor.data.settings.DataStoreThemePreference
import io.github.jithinspace.englishtutor.data.settings.EarlyReplies
import io.github.jithinspace.englishtutor.data.settings.KeystoreTokenCipher
import io.github.jithinspace.englishtutor.data.settings.LilySpeaks
import io.github.jithinspace.englishtutor.data.settings.ListenFirst
import io.github.jithinspace.englishtutor.data.settings.SessionLength
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import io.github.jithinspace.englishtutor.data.settings.TalkModePreference
import io.github.jithinspace.englishtutor.data.settings.ThemePreference
import io.github.jithinspace.englishtutor.data.settings.TokenCipher
import io.github.jithinspace.englishtutor.data.summary.DataStoreLateSummary
import io.github.jithinspace.englishtutor.data.summary.LateSummary
import io.github.jithinspace.englishtutor.data.summary.ServerSummarySource
import io.github.jithinspace.englishtutor.data.summary.SummarySource
import io.github.jithinspace.englishtutor.data.topic.DataStoreRecentTopics
import io.github.jithinspace.englishtutor.data.topic.RecentTopics
import io.github.jithinspace.englishtutor.data.words.KeepWorkingSource
import io.github.jithinspace.englishtutor.data.words.ServerKeepWorkingSource
import io.github.jithinspace.englishtutor.data.words.ServerWordsSource
import io.github.jithinspace.englishtutor.data.words.WordsSource
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

private const val CONNECT_TIMEOUT_SECONDS = 15L
private const val WRITE_TIMEOUT_SECONDS = 60L
private const val READ_TIMEOUT_SECONDS = 120L

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true }

    /** A turn runs speech-to-text, Claude and text-to-speech, so reads can take a while. */
    @Provides
    @Singleton
    fun okHttpClient(): OkHttpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun settingsDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds
    abstract fun tutorRepository(impl: DefaultTutorRepository): TutorRepository

    @Binds
    abstract fun settingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    abstract fun accountRepository(impl: DefaultAccountRepository): AccountRepository

    @Binds
    abstract fun inviteRedeemer(impl: ApiInviteRedeemer): InviteRedeemer

    @Binds
    abstract fun earlyReplies(impl: DataStoreEarlyReplies): EarlyReplies

    @Binds
    abstract fun themePreference(impl: DataStoreThemePreference): ThemePreference

    @Binds
    abstract fun talkModePreference(impl: DataStoreTalkModePreference): TalkModePreference

    @Binds
    abstract fun sessionLength(impl: DataStoreSessionLength): SessionLength

    @Binds
    abstract fun recentTopics(impl: DataStoreRecentTopics): RecentTopics

    @Binds
    abstract fun focusRepository(impl: DataStoreFocusRepository): FocusRepository

    @Binds
    abstract fun lateSummary(impl: DataStoreLateSummary): LateSummary

    @Binds
    abstract fun feedbackRepository(impl: DataStoreFeedbackRepository): FeedbackRepository

    @Binds
    abstract fun profileRepository(impl: DefaultProfileRepository): ProfileRepository

    @Binds
    abstract fun consentRepository(impl: DefaultConsentRepository): ConsentRepository

    @Binds
    abstract fun requestInfo(impl: AndroidRequestInfo): RequestInfo

    @Binds
    abstract fun audioCompressor(impl: AacCompressor): AudioCompressor

    @Binds
    abstract fun networkState(impl: AndroidNetworkState): NetworkState

    @Binds
    abstract fun connectionChecker(impl: StatsConnectionChecker): ConnectionChecker

    @Binds
    abstract fun tutorApiFactory(impl: RetrofitTutorApiFactory): TutorApiFactory

    @Binds
    abstract fun guideAudio(impl: ServerGuideAudio): GuideAudio
}

/** The token's encryption, in a module of its own: the phone's key store does not exist in a journey test. */
@Module
@InstallIn(SingletonComponent::class)
abstract class SecurityBindingsModule {
    @Binds
    abstract fun tokenCipher(impl: KeystoreTokenCipher): TokenCipher
}

/** The microphone and the speaker, in a module of their own so a journey test can swap just these two. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AudioBindingsModule {
    @Binds
    abstract fun recorder(impl: AudioRecordRecorder): Recorder

    @Binds
    abstract fun player(impl: MediaPlayerPlayer): Player
}

/** Lily's voice outside a session (#300): the line audio, the polite rules and the one switch. */
@Module
@InstallIn(SingletonComponent::class)
abstract class VoiceBindingsModule {
    @Binds
    abstract fun pageAudio(impl: ServerPageAudio): PageAudio

    @Binds
    abstract fun politeness(impl: AndroidPoliteness): Politeness

    @Binds
    abstract fun nameVoice(impl: ServerNameVoice): NameVoice

    @Binds
    abstract fun wordsSource(impl: ServerWordsSource): WordsSource

    @Binds
    abstract fun summarySource(impl: ServerSummarySource): SummarySource

    @Binds
    abstract fun summaryVoice(impl: PageSummaryVoice): SummaryVoice

    @Binds
    abstract fun keepWorkingSource(impl: ServerKeepWorkingSource): KeepWorkingSource

    @Binds
    abstract fun lilySpeaks(impl: DataStoreLilySpeaks): LilySpeaks

    @Binds
    abstract fun listenFirst(impl: DataStoreListenFirst): ListenFirst
}
