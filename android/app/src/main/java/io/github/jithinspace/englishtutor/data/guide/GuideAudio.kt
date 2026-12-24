package io.github.jithinspace.englishtutor.data.guide

import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** What the tutor reads on an onboarding page: a fixed line by [key], or (consent) the [text] shown on the page. */
data class GuideClip(
    val key: String,
    val text: String? = null,
    /** Consent only: whether the server adds its closing line (the whole page yes, one opened line no). */
    val closing: Boolean = true,
)

/** The audio of the spoken guide. Null on any failure: the pill then shows Off and nothing speaks. */
interface GuideAudio {
    suspend fun load(clip: GuideClip): ReplyAudio?
}

@Singleton
class ServerGuideAudio
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
    ) : GuideAudio {
        // The same words are read again when the learner goes back; the server makes them once, the phone keeps them.
        private val cache = HashMap<GuideClip, ReplyAudio>()

        override suspend fun load(clip: GuideClip): ReplyAudio? {
            val kept = synchronized(cache) { cache[clip] }
            if (kept != null) return kept
            val audio = fetch(clip) ?: return null
            synchronized(cache) { cache[clip] = audio }
            return audio
        }

        private suspend fun fetch(clip: GuideClip): ReplyAudio? {
            val baseUrl = settings.serverUrl() ?: return null
            val api = apiFactory.createGuide(baseUrl)
            val text = clip.text
            return try {
                val body = if (text != null) api.consent(GuideConsentDto(text, clip.closing)) else api.clip(clip.key)
                ReplyAudio(body.use { it.bytes() }, FORMAT)
            } catch (_: HttpException) {
                null
            } catch (_: IOException) {
                null
            }
        }

        private companion object {
            const val FORMAT = "mp3"
        }
    }
