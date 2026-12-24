package io.github.jithinspace.englishtutor.data.feedback

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import io.github.jithinspace.englishtutor.data.RequestInfo
import io.github.jithinspace.englishtutor.data.api.FeedbackDto
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import io.github.jithinspace.englishtutor.data.settings.UserData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** The kinds of feedback the server knows; [wire] is the value it expects. */
enum class FeedbackKind(
    val wire: String,
) {
    Bug("bug"),
    Idea("idea"),
    Tutor("tutor"),
    Other("other"),
}

/** What a piece of feedback is about: up to three can be chosen. [wire] is the value the server expects. */
enum class FeedbackTopic(
    val wire: String,
) {
    Voice("voice"),
    Conversation("conversation"),
    Design("design"),
    Speed("speed"),
    Problem("problem"),
    Idea("idea"),
}

/** What happened to a piece of feedback. */
enum class FeedbackResult {
    /** The server has it (or can never take it, so there is nothing left to do). */
    Sent,

    /** It could not be sent now; it is kept on the phone and goes out later. */
    Saved,
}

/**
 * Feedback from the learner (#71). A rating belongs to a session; text can stand alone. It never blocks practice:
 * what cannot be sent now is kept on the phone and tried again by [flush].
 */
interface FeedbackRepository {
    /** How many items wait on the phone. */
    val pending: Flow<Int>

    suspend fun submit(
        sessionId: String?,
        rating: Int?,
        text: String,
        kind: FeedbackKind,
        topics: List<FeedbackTopic> = emptyList(),
    ): FeedbackResult

    /** Tries to send what is waiting, oldest first, and stops at the first one that still cannot go. */
    suspend fun flush()
}

@Serializable
internal data class FeedbackItem(
    val sessionId: String? = null,
    val rating: Int? = null,
    val text: String = "",
    val kind: String = "other",
    val appVersion: String = "",
    val deviceModel: String = "",
    val network: String = "",
    val topics: List<String> = emptyList(),
)

private enum class Attempt { Sent, Retry, Drop }

class DataStoreFeedbackRepository
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
        private val info: RequestInfo,
    ) : FeedbackRepository {
        private val json = Json { ignoreUnknownKeys = true }
        private val serializer = ListSerializer(FeedbackItem.serializer())
        private val lock = Mutex()

        override val pending: Flow<Int> = dataStore.data.map { prefs -> prefs[KEY]?.let(::decode).orEmpty().size }

        override suspend fun submit(
            sessionId: String?,
            rating: Int?,
            text: String,
            kind: FeedbackKind,
            topics: List<FeedbackTopic>,
        ): FeedbackResult {
            val item =
                FeedbackItem(
                    sessionId = sessionId,
                    rating = rating,
                    text = text.trim().take(MAX_TEXT),
                    kind = kind.wire,
                    appVersion = info.appVersion(),
                    deviceModel = info.deviceModel(),
                    network = info.networkType(),
                    topics = topics.map { it.wire },
                )
            return lock.withLock {
                if (attempt(item) == Attempt.Retry) {
                    enqueue(item)
                    FeedbackResult.Saved
                } else {
                    FeedbackResult.Sent
                }
            }
        }

        override suspend fun flush() {
            lock.withLock {
                for (item in queue()) {
                    if (attempt(item) == Attempt.Retry) return
                    remove(item)
                }
            }
        }

        private suspend fun attempt(item: FeedbackItem): Attempt {
            val server = settings.serverSettings() ?: return Attempt.Retry
            val api = apiFactory.create(server)
            val body =
                FeedbackDto(
                    item.rating,
                    item.text,
                    item.kind,
                    item.appVersion,
                    item.deviceModel,
                    item.network,
                    item.topics,
                )
            return try {
                if (item.sessionId != null && item.rating != null) {
                    api.sessionFeedback(item.sessionId, body)
                } else {
                    api.feedback(body)
                }
                Attempt.Sent
            } catch (e: HttpException) {
                classify(e.code(), item)
            } catch (_: IOException) {
                Attempt.Retry
            } catch (_: SerializationException) {
                Attempt.Sent // the server took it; only its answer was unreadable
            }
        }

        /** 401 may be fixed in Settings and 429 or 5xx pass, so those wait; any other refusal never will work. */
        private suspend fun classify(
            code: Int,
            item: FeedbackItem,
        ): Attempt =
            when {
                code == HTTP_NOT_FOUND && item.rating != null && item.text.isNotBlank() ->
                    // The session is gone from the server: keep the words as general feedback.
                    attempt(item.copy(sessionId = null, rating = null))
                code == HTTP_UNAUTHORIZED || code == HTTP_TOO_MANY || code >= HTTP_SERVER_ERROR -> Attempt.Retry
                else -> Attempt.Drop
            }

        private suspend fun queue(): List<FeedbackItem> =
            dataStore.data
                .first()[KEY]
                ?.let(::decode)
                .orEmpty()

        private suspend fun enqueue(item: FeedbackItem) {
            dataStore.edit { prefs ->
                val current = prefs[KEY]?.let(::decode).orEmpty()
                // The server keeps one rating per session, so a newer one replaces the older.
                val kept = current.filterNot { item.sessionId != null && it.sessionId == item.sessionId }
                prefs[KEY] = json.encodeToString(serializer, (kept + item).takeLast(MAX_QUEUE))
            }
        }

        private suspend fun remove(item: FeedbackItem) {
            dataStore.edit { prefs ->
                val current = prefs[KEY]?.let(::decode).orEmpty()
                prefs[KEY] = json.encodeToString(serializer, current - item)
            }
        }

        private fun decode(text: String): List<FeedbackItem> =
            try {
                json.decodeFromString(serializer, text)
            } catch (_: SerializationException) {
                emptyList()
            }

        private companion object {
            val KEY = UserData.FEEDBACK_QUEUE
            const val MAX_TEXT = 1000
            const val MAX_QUEUE = 20
            const val HTTP_UNAUTHORIZED = 401
            const val HTTP_NOT_FOUND = 404
            const val HTTP_TOO_MANY = 429
            const val HTTP_SERVER_ERROR = 500
        }
    }
