package io.github.jithinspace.englishtutor.ui.welcome

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.profile.AgeGroup
import io.github.jithinspace.englishtutor.data.profile.Level

/** The welcome steps, in order. [wire] is the name the server logs for the step (names only, never answers). */
enum class WelcomeStep(
    val wire: String,
) {
    Name("name"),

    /** The tutor's name. The server only knows the other steps by name, so this one is never reported. */
    Tutor("tutor_name"),
    Why("goals"),
    Work("work"),
    Level("level"),
    Age("age_group"),
    Guide("talk_guide"),
}

/** Why the learner wants better English. [topic] is what Lily hears; it stays English whatever the app language. */
enum class Goal(
    @StringRes val label: Int,
    val topic: String,
    @DrawableRes val icon: Int,
) {
    Interviews(R.string.welcome_goal_interviews, "Job interviews", R.drawable.ic_briefcase),
    Meetings(R.string.welcome_goal_meetings, "Meetings and calls", R.drawable.ic_video_camera),
    Clients(R.string.welcome_goal_clients, "Talking to clients", R.drawable.ic_users_three),
    Abroad(R.string.welcome_goal_abroad, "Studying abroad", R.drawable.ic_globe),
    Daily(R.string.welcome_goal_daily, "Daily life", R.drawable.ic_house),
    Confidence(R.string.welcome_goal_confidence, "Confidence", R.drawable.ic_sparkle),
    Other(R.string.welcome_goal_other, "Other", R.drawable.ic_pencil_simple),
}

/** Suggestions for the work step; the learner may also type their own. */
enum class WorkField(
    @StringRes val label: Int,
    val value: String,
    @DrawableRes val icon: Int,
) {
    Software(R.string.welcome_work_software, "Software", R.drawable.ic_code),
    Healthcare(R.string.welcome_work_healthcare, "Healthcare", R.drawable.ic_heart),
    Education(R.string.welcome_work_education, "Education", R.drawable.ic_book_open),
    Finance(R.string.welcome_work_finance, "Finance", R.drawable.ic_chart_bar),
    Sales(R.string.welcome_work_sales, "Sales and marketing", R.drawable.ic_megaphone),
    Engineering(R.string.welcome_work_engineering, "Engineering", R.drawable.ic_gear_six),
    Student(R.string.welcome_work_student, "Student", R.drawable.ic_graduation_cap),
    Business(R.string.welcome_work_business, "Business owner", R.drawable.ic_storefront),
}

/** How the learner describes their English; each maps to a profile [Level]. */
enum class LevelChoice(
    val level: Level,
    @StringRes val title: Int,
    @StringRes val text: Int,
) {
    Starting(Level.Beginner, R.string.welcome_level_starting, R.string.welcome_level_starting_text),
    Getting(Level.Intermediate, R.string.welcome_level_getting, R.string.welcome_level_getting_text),
    Nearly(Level.Advanced, R.string.welcome_level_nearly, R.string.welcome_level_nearly_text),
}

/** The age ranges, as the screen words them. */
enum class AgeChoice(
    val group: AgeGroup,
    @StringRes val label: Int,
) {
    From18(AgeGroup.From18To24, R.string.welcome_age_18),
    From25(AgeGroup.From25To34, R.string.welcome_age_25),
    From35(AgeGroup.From35To44, R.string.welcome_age_35),
    Over45(AgeGroup.Over45, R.string.welcome_age_45),
    PreferNot(AgeGroup.PreferNotToSay, R.string.welcome_age_none),
}

/** The key of this step's spoken line on the server (`GET /guide/{key}`, join-flow spec 11). */
val WelcomeStep.guideKey: String
    get() =
        when (this) {
            WelcomeStep.Name -> "name"
            WelcomeStep.Tutor -> "tutor"
            WelcomeStep.Why -> "why"
            WelcomeStep.Work -> "work"
            WelcomeStep.Level -> "level"
            WelcomeStep.Age -> "age"
            WelcomeStep.Guide -> "guide"
        }

/** The tutor names offered on the tutor step; the learner may type their own instead. */
val TUTOR_NAMES = listOf("Lily", "Asha", "Maya", "Leela")

/** The longest tutor name the learner can type. */
const val MAX_TUTOR_NAME = 20

/** What is wrong with a tutor name the learner typed: the rule of a name, but at most [MAX_TUTOR_NAME] characters. */
fun tutorNameProblem(name: String): NameProblem? =
    if (name.length > MAX_TUTOR_NAME) NameProblem.TooLong else nameProblem(name)
