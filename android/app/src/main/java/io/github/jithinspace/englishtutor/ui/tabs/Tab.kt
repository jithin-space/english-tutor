package io.github.jithinspace.englishtutor.ui.tabs

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.jithinspace.englishtutor.R

enum class Tab(
    val route: String,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
) {
    Home("home", R.string.tab_home, R.drawable.ic_house),
    Progress("progress", R.string.tab_progress, R.drawable.ic_chart_bar),
    Settings("settings", R.string.tab_settings, R.drawable.ic_gear_six),
}
