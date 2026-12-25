package io.github.jithinspace.englishtutor

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dagger.hilt.android.AndroidEntryPoint
import io.github.jithinspace.englishtutor.data.auth.InviteInbox
import io.github.jithinspace.englishtutor.data.consent.OnboardingStatus
import io.github.jithinspace.englishtutor.data.settings.ThemeChoice
import io.github.jithinspace.englishtutor.ui.TutorNameViewModel
import io.github.jithinspace.englishtutor.ui.connect.ConnectScreen
import io.github.jithinspace.englishtutor.ui.connect.InviteScreen
import io.github.jithinspace.englishtutor.ui.consent.ConsentScreen
import io.github.jithinspace.englishtutor.ui.consent.KeepsScreen
import io.github.jithinspace.englishtutor.ui.conversation.ConversationScreen
import io.github.jithinspace.englishtutor.ui.feedback.FeedbackScreen
import io.github.jithinspace.englishtutor.ui.home.HomeScreen
import io.github.jithinspace.englishtutor.ui.past.PAST_ID_ARG
import io.github.jithinspace.englishtutor.ui.past.PastConversationsScreen
import io.github.jithinspace.englishtutor.ui.past.PastDetailScreen
import io.github.jithinspace.englishtutor.ui.profile.ProfileScreen
import io.github.jithinspace.englishtutor.ui.progress.LateSummaryScreen
import io.github.jithinspace.englishtutor.ui.progress.ProgressScreen
import io.github.jithinspace.englishtutor.ui.settings.DisplayPrefsViewModel
import io.github.jithinspace.englishtutor.ui.settings.SettingsPage
import io.github.jithinspace.englishtutor.ui.settings.SettingsPageActions
import io.github.jithinspace.englishtutor.ui.settings.SettingsPageScreen
import io.github.jithinspace.englishtutor.ui.settings.SettingsScreen
import io.github.jithinspace.englishtutor.ui.tabs.Tab
import io.github.jithinspace.englishtutor.ui.tabs.TabBar
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme
import io.github.jithinspace.englishtutor.ui.theme.LocalTutorName
import io.github.jithinspace.englishtutor.ui.welcome.WelcomeScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var inviteInbox: InviteInbox

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash goes with the first drawn frame. No keep-on-screen condition, so it never waits for the network.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) offerInvite(intent)
        setContent {
            val theme by hiltViewModel<DisplayPrefsViewModel>().theme.collectAsStateWithLifecycle()
            val dark =
                when (theme) {
                    ThemeChoice.System -> isSystemInDarkTheme()
                    ThemeChoice.Light -> false
                    ThemeChoice.Dark -> true
                }
            // The status and navigation bars follow the chosen theme, not only the phone's.
            DisposableEffect(dark) {
                val bar =
                    if (dark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
                onDispose {}
            }
            EnglishTutorTheme(darkTheme = dark) {
                val tutorName by hiltViewModel<TutorNameViewModel>().name.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalTutorName provides tutorName) {
                    TutorNavigation()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        offerInvite(intent)
    }

    private fun offerInvite(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) inviteInbox.offer(intent.dataString)
    }
}

private const val ROUTE_PRACTICE = "practice"
private const val ARG_TOPIC = "topic"
private const val ARG_SUGGESTION = "suggestion"
private const val ARG_CONTINUE = "continue"
private const val ROUTE_PRACTICE_PATTERN =
    "$ROUTE_PRACTICE?$ARG_TOPIC={$ARG_TOPIC}&$ARG_SUGGESTION={$ARG_SUGGESTION}&$ARG_CONTINUE={$ARG_CONTINUE}"
private const val ROUTE_PAST = "past"
private const val ROUTE_LATE_SUMMARY = "late-summary"
private const val ROUTE_PAST_DETAIL = "$ROUTE_PAST/{$PAST_ID_ARG}"
private const val KEY_DELETE = "delete"
private const val ROUTE_CONNECT = "connect"
private const val ROUTE_TOKEN = "token"
private const val ROUTE_FEEDBACK = "feedback"
private const val ROUTE_KEEPS = "keeps"
private const val ROUTE_PROFILE = "profile"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_ADVANCED = "advanced"
private const val ROUTE_SETTINGS_PAGE = "settings-page"
private const val SETTINGS_PAGE_ARG = "page"
private const val ROUTE_SWITCH = "switch"
private const val ROUTE_CONSENT = "consent"
private const val ROUTE_WELCOME = "welcome"
private const val ROUTE_INVITE = "invite"

/** An invite link opened the app (#268): the "You're invited" page, over wherever the learner is. */
private fun NavGraphBuilder.inviteRoute(
    navController: NavController,
    root: RootViewModel,
    scope: CoroutineScope,
    connected: Boolean,
) {
    composable(ROUTE_INVITE) {
        InviteScreen(
            incoming = root::takeInvite,
            onJoined = { navController.openAfterJoin(scope, root) },
            onClose = { if (!navController.popBackStack()) navController.navigate(ROUTE_CONNECT) },
            onTypeInstead = {
                // A learner who already has a server gets the page with Cancel.
                val target = if (connected) ROUTE_SWITCH else ROUTE_CONNECT
                navController.navigate(target) { popUpTo(ROUTE_INVITE) { inclusive = true } }
            },
        )
    }
}

@Composable
private fun InviteLinkEffect(
    root: RootViewModel,
    navController: NavController,
) {
    val incoming by root.incomingInvite.collectAsStateWithLifecycle()
    LaunchedEffect(incoming) {
        if (incoming != null) navController.navigate(ROUTE_INVITE) { launchSingleTop = true }
    }
}

@Composable
private fun TutorNavigation(root: RootViewModel = hiltViewModel()) {
    // Checked once at launch: the Connect page is the start until a server is saved, so Home is never first.
    // A learner who has not agreed yet, or has not seen the welcome flow, starts on those pages.
    val start by produceState<StartStep?>(initialValue = null) { value = root.startStep() }
    val startStep = start ?: return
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
    InviteLinkEffect(root, navController)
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
            startDestination =
                when (startStep) {
                    StartStep.Connect -> ROUTE_CONNECT
                    StartStep.Consent -> ROUTE_CONSENT
                    StartStep.Welcome -> ROUTE_WELCOME
                    StartStep.Home -> Tab.Home.route
                },
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Tab.Home.route) {
                HomeScreen(
                    onStartSession = { topic, suggestionId ->
                        navController.navigate(practiceRoute(topic, suggestionId))
                    },
                    onOpenSettings = { navController.openSettings() },
                    onContinue = { navController.navigate(practiceRoute(null, continueId = it.id)) },
                    onOpenPast = { navController.navigate(ROUTE_PAST) },
                )
            }
            composable(Tab.Progress.route) {
                ProgressScreen(
                    onOpenSettings = { navController.openSettings() },
                    onOpenPast = { navController.navigate(ROUTE_PAST) },
                    onPractise = { navController.navigate(practiceRoute(null)) },
                    onOpenLateSummary = { navController.navigate(ROUTE_LATE_SUMMARY) },
                )
            }
            composable(ROUTE_LATE_SUMMARY) {
                LateSummaryScreen(onBack = { navController.popBackStack() })
            }
            composable(ROUTE_PAST) { entry ->
                val deleteRequest by entry.savedStateHandle.getStateFlow<String?>(KEY_DELETE, null).collectAsState()
                PastConversationsScreen(
                    onBack = { navController.popBackStack() },
                    onContinue = { navController.navigate(practiceRoute(null, continueId = it.id)) },
                    onStart = { navController.navigate(practiceRoute(null)) },
                    onOpen = { navController.navigate("$ROUTE_PAST/${Uri.encode(it.id)}") },
                    deleteRequest = deleteRequest,
                    onDeleteHandled = { entry.savedStateHandle[KEY_DELETE] = null },
                )
            }
            composable(
                ROUTE_PAST_DETAIL,
                arguments = listOf(navArgument(PAST_ID_ARG) { type = NavType.StringType }),
            ) {
                PastDetailScreen(
                    onBack = { navController.popBackStack() },
                    onContinue = { navController.navigate(practiceRoute(null, continueId = it.id)) },
                    onDelete = { id ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(KEY_DELETE, id)
                        navController.popBackStack()
                    },
                )
            }
            composable(ROUTE_SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.openTab(Tab.Home) },
                    onOpenPage = { navController.navigate("$ROUTE_SETTINGS_PAGE/${it.name}") },
                    onOpenProfile = { navController.navigate(ROUTE_PROFILE) },
                    onSignedOut = { navController.signedOut() },
                )
            }
            composable(
                "$ROUTE_SETTINGS_PAGE/{$SETTINGS_PAGE_ARG}",
                arguments = listOf(navArgument(SETTINGS_PAGE_ARG) { type = NavType.StringType }),
            ) { entry ->
                val page = SettingsPage.entries.firstOrNull { it.name == entry.arguments?.getString(SETTINGS_PAGE_ARG) }
                if (page != null) {
                    SettingsPageScreen(
                        page,
                        SettingsPageActions(
                            onBack = { navController.popBackStack() },
                            onOpenFeedback = { navController.navigate(ROUTE_FEEDBACK) },
                            onOpenKeeps = { navController.navigate(ROUTE_KEEPS) },
                            onSignedOut = { navController.signedOut() },
                            onOpenAdvanced = { navController.navigate(ROUTE_ADVANCED) },
                            onScanNewCode = { navController.navigate(ROUTE_SWITCH) },
                        ),
                    )
                }
            }
            composable(ROUTE_ADVANCED) {
                SettingsScreen(
                    advanced = true,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.openTab(Tab.Home) },
                )
            }
            composable(ROUTE_SWITCH) {
                // "Scan a new code": the same join as first time, after one confirm; Cancel returns to Settings.
                ConnectScreen(
                    switching = true,
                    onCancelSwitch = { navController.popBackStack() },
                    // A new server knows nothing of this person yet: ask it what is open, as on a first join.
                    onJoined = { navController.openAfterJoin(scope, root) },
                    onUseToken = {},
                )
            }
            composable(ROUTE_PROFILE) { ProfileScreen(onBack = { navController.popBackStack() }) }
            composable(ROUTE_KEEPS) {
                KeepsScreen(onBack = { navController.popBackStack() }, onErased = { navController.signedOut() })
            }
            composable(ROUTE_FEEDBACK) { FeedbackScreen(onBack = { navController.popBackStack() }) }
            composable(ROUTE_CONSENT) {
                // First time (from Connect or the first start) the welcome questions follow; a later ask is alone.
                val first =
                    navController.previousBackStackEntry?.destination?.route.let {
                        it == null || it == ROUTE_CONNECT || it == ROUTE_SWITCH
                    }
                // The "1 of 6" line is for someone whose welcome questions still follow, not for a learner who has
                // done them and only has to accept a newer notice.
                val welcomeFollows by produceState(first) { value = root.onboarding().needsWelcome }
                ConsentScreen(
                    withWelcome = welcomeFollows,
                    onDone = {
                        if (first) {
                            // First time: on to the welcome flow, or Home when it is done already.
                            scope.launch(Dispatchers.Main.immediate) { navController.openFirstPage(root.onboarding()) }
                        } else {
                            navController.popBackStack()
                        }
                    },
                )
            }
            composable(ROUTE_WELCOME) {
                WelcomeScreen(
                    onDone = { topic ->
                        navController.navigate(Tab.Home.route) { popUpTo(navController.graph.id) { inclusive = true } }
                        if (topic != null) navController.navigate(practiceRoute(topic))
                    },
                    onLeave = { navController.popBackStack() },
                )
            }
            inviteRoute(navController, root, scope, connected = startStep != StartStep.Connect)
            composable(ROUTE_CONNECT) {
                ConnectScreen(
                    // Before any question: a new learner agrees first. Back from that page is Connect.
                    onJoined = { navController.openAfterJoin(scope, root) },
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
                        navArgument(ARG_SUGGESTION) {
                            type = NavType.StringType
                            nullable = true
                        },
                        navArgument(ARG_CONTINUE) {
                            type = NavType.StringType
                            nullable = true
                        },
                    ),
            ) { entry ->
                ConversationScreen(
                    topic = entry.arguments?.getString(ARG_TOPIC),
                    suggestionId = entry.arguments?.getString(ARG_SUGGESTION),
                    continueSessionId = entry.arguments?.getString(ARG_CONTINUE),
                    onOpenSettings = { navController.openSettings() },
                    onHome = { navController.openTab(Tab.Home) },
                    onOpenProgress = { navController.openTab(Tab.Progress) },
                    startOnOpen = true,
                )
            }
        }
    }
}

/**
 * The practice screen for a session on [topic], or on one the tutor picks when it is null. With a [suggestionId] the
 * session starts Lily's suggestion (the server decides the topic).
 */
private fun practiceRoute(
    topic: String?,
    suggestionId: String? = null,
    continueId: String? = null,
): String {
    val args =
        listOfNotNull(
            topic?.let { "$ARG_TOPIC=${Uri.encode(it)}" },
            suggestionId?.let { "$ARG_SUGGESTION=${Uri.encode(it)}" },
            continueId?.let { "$ARG_CONTINUE=${Uri.encode(it)}" },
        )
    return if (args.isEmpty()) ROUTE_PRACTICE else "$ROUTE_PRACTICE?${args.joinToString("&")}"
}

/** Back to the Connect page after signing out or erasing: nothing of the old session stays on the stack. */
internal fun NavHostController.signedOut() {
    navigate(ROUTE_CONNECT) { popUpTo(graph.id) { inclusive = true } }
}

/** Settings and the account sit behind the avatar: a page of their own, and Back returns. */
internal fun NavHostController.openSettings() {
    navigate(ROUTE_SETTINGS) { launchSingleTop = true }
}

/**
 * Switching tabs keeps one copy of each screen and no history of tab hops. Home is the base of the stack once the
 * first questions are done (Connect, consent and Welcome leave for good), so the hops pop up to Home itself. The
 * graph's start destination is not used: for a new learner it is Welcome, which is gone from the stack, and popping
 * up to it did nothing, so "Back to Home" in the Summary stayed where it was.
 */
internal fun NavHostController.openTab(tab: Tab) {
    if (tab == Tab.Home && popBackStack(Tab.Home.route, inclusive = false)) return
    navigate(tab.route) {
        popUpTo(Tab.Home.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** After joining and agreeing: the welcome flow for someone new, else Home. Connect and consent leave for good. */
private fun NavController.openAfterJoin(
    scope: CoroutineScope,
    root: RootViewModel,
) {
    // Navigating must happen on the main thread, whichever thread the network answer arrived on.
    scope.launch(Dispatchers.Main.immediate) {
        val status = root.onboarding()
        if (status.needsConsent) navigate(ROUTE_CONSENT) else openFirstPage(status)
    }
}

private fun NavController.openFirstPage(status: OnboardingStatus) {
    val target = if (status.needsWelcome) ROUTE_WELCOME else Tab.Home.route
    navigate(target) { popUpTo(graph.id) { inclusive = true } }
}
