package io.github.jithinspace.englishtutor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import io.github.jithinspace.englishtutor.ui.conversation.ConversationScreen
import io.github.jithinspace.englishtutor.ui.home.HomeScreen
import io.github.jithinspace.englishtutor.ui.progress.ProgressScreen
import io.github.jithinspace.englishtutor.ui.settings.SettingsScreen
import io.github.jithinspace.englishtutor.ui.tabs.Tab
import io.github.jithinspace.englishtutor.ui.tabs.TabBar
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EnglishTutorTheme {
                TutorNavigation()
            }
        }
    }
}

private const val ROUTE_PRACTICE = "practice"

@Composable
private fun TutorNavigation() {
    val navController = rememberNavController()
    val route by navController.currentBackStackEntryAsState()
    val tab = Tab.entries.find { it.route == route?.destination?.route }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // Screens handle their own status bar space; the tab bar handles the navigation bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { if (tab != null) TabBar(selected = tab, onSelect = { navController.openTab(it) }) },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Tab.Home.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Tab.Home.route) {
                HomeScreen(
                    onStartSession = { navController.navigate(ROUTE_PRACTICE) },
                    onOpenSettings = { navController.openTab(Tab.Settings) },
                )
            }
            composable(Tab.Progress.route) { ProgressScreen() }
            composable(Tab.Settings.route) { SettingsScreen(onSaved = { navController.openTab(Tab.Home) }) }
            composable(ROUTE_PRACTICE) {
                ConversationScreen(
                    onOpenSettings = { navController.openTab(Tab.Settings) },
                    onHome = { navController.openTab(Tab.Home) },
                    startOnOpen = true,
                )
            }
        }
    }
}

/** Switching tabs keeps one copy of each screen and no history of tab hops. */
private fun NavHostController.openTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
