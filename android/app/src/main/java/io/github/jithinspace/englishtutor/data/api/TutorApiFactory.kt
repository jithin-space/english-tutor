package io.github.jithinspace.englishtutor.data.api

import io.github.jithinspace.englishtutor.data.RequestInfo
import io.github.jithinspace.englishtutor.data.guide.GuideApi
import io.github.jithinspace.englishtutor.data.settings.ServerSettings
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Builds a [TutorApi] for the server the learner configured in settings. */
interface TutorApiFactory {
    fun create(settings: ServerSettings): TutorApi

    /** An API without a token, for calls made before the phone has one (joining with an invite code). */
    fun createAnonymous(baseUrl: String): AuthApi

    /** The public spoken-guide calls (onboarding pages), which need no token. */
    fun createGuide(baseUrl: String): GuideApi
}

@Singleton
class RetrofitTutorApiFactory
    @Inject
    constructor(
        private val client: OkHttpClient,
        private val json: Json,
        private val info: RequestInfo,
    ) : TutorApiFactory {
        private var cached: Pair<ServerSettings, TutorApi>? = null

        @Synchronized
        override fun create(settings: ServerSettings): TutorApi {
            cached?.let { (cachedSettings, api) -> if (cachedSettings == settings) return api }
            val api = build(settings.baseUrl, settings.token).create(TutorApi::class.java)
            cached = settings to api
            return api
        }

        override fun createAnonymous(baseUrl: String): AuthApi =
            build(baseUrl, token = null).create(AuthApi::class.java)

        override fun createGuide(baseUrl: String): GuideApi = build(baseUrl, token = null).create(GuideApi::class.java)

        private fun build(
            baseUrl: String,
            token: String?,
        ): Retrofit {
            val http = client.newBuilder().addInterceptor { chain -> chain.proceed(withInfo(chain, token)) }.build()
            return Retrofit
                .Builder()
                .baseUrl(baseUrl)
                .client(http)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
        }

        private fun withInfo(
            chain: Interceptor.Chain,
            token: String?,
        ): Request {
            val builder =
                chain
                    .request()
                    .newBuilder()
                    .header("X-App-Version", info.appVersion())
                    .header("X-Network-Type", info.networkType())
                    .header("X-Timezone", ZoneId.systemDefault().id)
            if (token != null) builder.header("Authorization", "Bearer $token")
            return builder.build()
        }
    }
