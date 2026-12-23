package io.github.jithinspace.englishtutor

import android.net.Uri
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dagger.hilt.android.AndroidEntryPoint
import io.github.jithinspace.englishtutor.ui.TutorNameViewModel
import io.github.jithinspace.englishtutor.ui.connect.ConnectScreen
import io.github.jithinspace.englishtutor.ui.consent.ConsentScreen
import io.github.jithinspace.englishtutor.ui.conversation.ConversationScreen
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackScreen
import io.github.jithinspace.englishtutor.ui.home.HomeScreen
import io.github.jithinspace.englishtutor.ui.profile.ProfileScreen
import io.github.jithinspace.englishtutor.ui.progress.ProgressScreen
import io.github.jithinspace.englishtutor.ui.settings.SettingsScreen
import io.github.jithinspace.englishtutor.ui.tabs.Tab
import io.github.jithinspace.englishtutor.ui.tabs.TabBar
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme
import io.github.jithinspace.englishtutor.ui.theme.LocalTutorName
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash goes with the first drawn frame. No keep-on-screen condition, so it never waits for the network.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EnglishTutorTheme {
                val tutorName by hiltViewModel<TutorNameViewModel>().name.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalTutorName provides tutorName) {
                    TutorNavigation()
                }
            }
        }
    }
}

private const val ROUTE_PRACTICE = "practice"
private const val ARG_TOPIC = "topic"
private const val ROUTE_PRACTICE_PATTERN = "$ROUTE_PRACTICE?$ARG_TOPIC={$ARG_TOPIC}"
private const val ROUTE_CONNECT = "connect"
private const val ROUTE_TOKEN = "token"
private const val ROUTE_FEEDBACK = "feedback"
private const val ROUTE_PROFILE = "profile"
private const val ROUTE_CONSENT = "consent"

@Composable
private fun TutorNavigation(root: RootViewModel = hiltViewModel()) {
    // Checked once at launch: the Connect page is the start until a server is saved, so Home is never first.
    val configured by produceState<Boolean?>(initialValue = null) { value = root.isConfigured() }
    val startsConfigured = configured ?: return
    val navController = rememberNavController()
    // The server refused the token (revoked, or the account was switched off): back to Connect, which says why.
    LaunchedEffect(Unit) {
        root.tokenRefused.collect {
            root.forgetToken()
            navController.navigate(ROUTE_CONNECT) { popUpTo(navController.graph.id) { inclusive = true } }
        }
    }
    // The server wants the learner's consent (#114): show the page, and come back to where they were.
    LaunchedEffect(Unit) {
        root.consentRequired.collect {
            if (navController.currentDestination?.route != ROUTE_CONSENT) {
                navController.navigate(ROUTE_CONSENT) { launchSingleTop = true }
            }
        }
    }
    val scope = rememberCoroutineScope()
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
            startDestination = if (startsConfigured) Tab.Home.route else ROUTE_CONNECT,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Tab.Home.route) {
                HomeScreen(
                    onStartSession = { topic -> navController.navigate(practiceRoute(topic)) },
                    onOpenSettings = { navController.openTab(Tab.Settings) },
                )
            }
            composable(Tab.Progress.route) { ProgressScreen() }
            composable(Tab.Settings.route) {
                SettingsScreen(
                    onSaved = { navController.openTab(Tab.Home) },
                    onOpenFeedback = { navController.navigate(ROUTE_FEEDBACK) },
                    onOpenProfile = { navController.navigate(ROUTE_PROFILE) },
                    onSignedOut = {
                        navController.navigate(ROUTE_CONNECT) {
                            popUpTo(navController.graph.id) {
                                inclusive =
                                    true
                            }
                        }
                    },
                )
            }
            composable(ROUTE_PROFILE) { ProfileScreen(onBack = { navController.popBackStack() }) }
            composable(ROUTE_FEEDBACK) { FeedbackScreen(onBack = { navController.popBackStack() }) }
            composable(ROUTE_CONSENT) {
                ConsentScreen(
                    onDone = {
                        if (navController.previousBackStackEntry?.destination?.route == ROUTE_CONNECT) {
                            // First time, after joining: leave Connect for good, as after a join without this page.
                            navController.navigate(Tab.Home.route) { popUpTo(ROUTE_CONNECT) { inclusive = true } }
                        } else {
                            navController.popBackStack()
                        }
                    },
                )
            }
            composable(ROUTE_CONNECT) {
                ConnectScreen(
                    onJoined = {
                        scope.launch {
                            // Before any question: a new learner agrees first. Back from that page is Connect.
                            if (root.needsConsent()) {
                                navController.navigate(ROUTE_CONSENT)
                            } else {
                                navController.navigate(Tab.Home.route) { popUpTo(ROUTE_CONNECT) { inclusive = true } }
                            }
                        }
                    },
                    onUseToken = { navController.navigate(ROUTE_TOKEN) },
                )
            }
            composable(ROUTE_TOKEN) {
                SettingsScreen(
                    firstRun = true,
                    onSaved = {
                        // Leave Connect for good: Back from Home exits the app instead of returning here.
                        navController.navigate(Tab.Home.route) { popUpTo(ROUTE_CONNECT) { inclusive = true } }
                    },
                )
            }
            composable(
                ROUTE_PRACTICE_PATTERN,
                arguments =
                    listOf(
                        navArgument(ARG_TOPIC) {
                            type = NavType.StringType
                            nullable = true
                        },
                    ),
            ) { entry ->
                ConversationScreen(
                    topic = entry.arguments?.getString(ARG_TOPIC),
                    onOpenSettings = { navController.openTab(Tab.Settings) },
                    onHome = { navController.openTab(Tab.Home) },
                    startOnOpen = true,
                )
            }
        }
    }
}

/** The practice screen for a session on [topic], or on one the tutor picks when it is null. */
private fun practiceRoute(topic: String?): String =
    if (topic == null) ROUTE_PRACTICE else "$ROUTE_PRACTICE?$ARG_TOPIC=${Uri.encode(topic)}"

/** Switching tabs keeps one copy of each screen and no history of tab hops. */
private fun NavHostController.openTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
