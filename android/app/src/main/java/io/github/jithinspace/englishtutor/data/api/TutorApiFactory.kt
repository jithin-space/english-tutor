package io.github.jithinspace.englishtutor.data.api

import io.github.jithinspace.englishtutor.data.RequestInfo
import io.github.jithinspace.englishtutor.data.settings.ServerSettings
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import javax.inject.Inject
import javax.inject.Singleton

/** Builds a [TutorApi] for the server the learner configured in settings. */
interface TutorApiFactory {
    fun create(settings: ServerSettings): TutorApi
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
            val authedClient =
                client
                    .newBuilder()
                    .addInterceptor { chain ->
                        chain.proceed(
                            chain
                                .request()
                                .newBuilder()
                                .header("Authorization", "Bearer ${settings.token}")
                                .header("X-App-Version", info.appVersion())
                                .header("X-Network-Type", info.networkType())
                                .build(),
                        )
                    }.build()
            val api =
                Retrofit
                    .Builder()
                    .baseUrl(settings.baseUrl)
                    .client(authedClient)
                    .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                    .build()
                    .create(TutorApi::class.java)
            cached = settings to api
            return api
        }
    }
