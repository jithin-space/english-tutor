package io.github.jithinspace.englishtutor.data.profile

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.TutorNameHolder
import io.github.jithinspace.englishtutor.data.api.ProfileDto
import io.github.jithinspace.englishtutor.data.api.TutorApi
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.api.WelcomeDto
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject

enum class Level(
    val wire: String,
) {
    Beginner("beginner"),
    Intermediate("intermediate"),
    Advanced("advanced"),
}

enum class Strictness(
    val wire: String,
) {
    Gentle("gentle"),
    Normal("normal"),
    Strict("strict"),
}

enum class AgeGroup(
    val wire: String,
) {
    From18To24("18_24"),
    From25To34("25_34"),
    From35To44("35_44"),
    Over45("45_plus"),
    PreferNotToSay("prefer_not_to_say"),
}

/** What the learner says about themselves. Empty text means "not set". */
data class Profile(
    val displayName: String = "",
    val tutorName: String = "",
    /** The name used when [tutorName] is empty. Read only. */
    val defaultTutorName: String = "",
    val level: Level? = null,
    val strictness: Strictness? = null,
    val goals: String = "",
    val jobDomain: String = "",
    val nativeLanguage: String = "",
    val interests: List<String> = emptyList(),
    val dailyTargetMinutes: Int? = null,
    val ageGroup: AgeGroup? = null,
    /** True once the welcome flow was finished (on any phone). Read only. */
    val welcomed: Boolean = false,
    /** The session lengths the server offers, in minutes. Read only; empty from an older server. */
    val sessionMinutes: List<Int> = emptyList(),
    /** Wording tips on or off; null from an older server (the Settings switch is then hidden). */
    val wordingTips: Boolean? = null,
    /** English letters for how the name sounds (#278); empty: the name is said as it is written. */
    val nameSound: String = "",
)

interface ProfileRepository {
    suspend fun load(): Outcome<Profile>

    /** Sends the whole profile (the server clears any field left out) and returns what it kept. */
    suspend fun save(profile: Profile): Outcome<Profile>

    /** Tells the server the welcome flow is done. Only step names go, never the answers. */
    suspend fun finishWelcome(
        answered: List<String>,
        skipped: List<String>,
    ): Outcome<Profile>
}

class DefaultProfileRepository
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
        private val tutorNames: TutorNameHolder,
    ) : ProfileRepository {
        override suspend fun load(): Outcome<Profile> = call { it.profile().toModel() }.also(::remember)

        override suspend fun save(profile: Profile): Outcome<Profile> =
            call { it.saveProfile(profile.toDto()).toModel() }.also(::remember)

        override suspend fun finishWelcome(
            answered: List<String>,
            skipped: List<String>,
        ): Outcome<Profile> = call { it.finishWelcome(WelcomeDto(answered, skipped)).toModel() }.also(::remember)

        /** Keeps the name the screens show in step with the profile the server just answered with. */
        private fun remember(outcome: Outcome<Profile>) {
            if (outcome is Outcome.Success) {
                val profile = outcome.value
                tutorNames.set(profile.tutorName.ifBlank { profile.defaultTutorName })
            }
        }

        private suspend fun <T> call(block: suspend (TutorApi) -> T): Outcome<T> {
            val server = settings.serverSettings() ?: return Outcome.Failure(TutorError.NotConfigured)
            return try {
                Outcome.Success(block(apiFactory.create(server)))
            } catch (e: HttpException) {
                Outcome.Failure(
                    when (e.code()) {
                        HTTP_UNAUTHORIZED -> TutorError.Unauthorized
                        else -> TutorError.Server(e.code(), null)
                    },
                )
            } catch (_: SocketTimeoutException) {
                Outcome.Failure(TutorError.Timeout)
            } catch (_: IOException) {
                Outcome.Failure(TutorError.Network)
            } catch (_: SerializationException) {
                Outcome.Failure(TutorError.Server(code = 0, detail = null))
            }
        }

        private companion object {
            const val HTTP_UNAUTHORIZED = 401
        }
    }

private fun ProfileDto.toModel() =
    Profile(
        displayName = displayName.orEmpty(),
        tutorName = tutorName.orEmpty(),
        defaultTutorName = defaultTutorName.orEmpty(),
        level = Level.entries.firstOrNull { it.wire == level },
        strictness = Strictness.entries.firstOrNull { it.wire == strictness },
        goals = goals.orEmpty(),
        jobDomain = jobDomain.orEmpty(),
        nativeLanguage = nativeLanguage.orEmpty(),
        interests = interests,
        dailyTargetMinutes = dailyTargetMinutes,
        ageGroup = AgeGroup.entries.firstOrNull { it.wire == ageGroup },
        welcomed = welcomedAt != null,
        sessionMinutes = sessionMinutes,
        wordingTips = wordingTips,
        nameSound = nameSound.orEmpty(),
    )

private fun Profile.toDto() =
    ProfileDto(
        displayName = displayName.trim().ifEmpty { null },
        tutorName = tutorName.trim().ifEmpty { null },
        level = level?.wire,
        strictness = strictness?.wire,
        goals = goals.trim().ifEmpty { null },
        jobDomain = jobDomain.trim().ifEmpty { null },
        nativeLanguage = nativeLanguage.trim().ifEmpty { null },
        interests = interests,
        dailyTargetMinutes = dailyTargetMinutes,
        ageGroup = ageGroup?.wire,
        wordingTips = wordingTips,
        nameSound = nameSound.trim().ifEmpty { null },
    )
