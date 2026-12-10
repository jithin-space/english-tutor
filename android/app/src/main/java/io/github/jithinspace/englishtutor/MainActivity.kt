package io.github.jithinspace.englishtutor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import io.github.jithinspace.englishtutor.ui.conversation.ConversationScreen
import io.github.jithinspace.englishtutor.ui.settings.SettingsScreen
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EnglishTutorTheme {
                val navController = rememberNavController()
                NavHost(navController = navController, startDestination = ROUTE_CONVERSATION) {
                    composable(ROUTE_CONVERSATION) {
                        ConversationScreen(onOpenSettings = { navController.navigate(ROUTE_SETTINGS) })
                    }
                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }

    private companion object {
        const val ROUTE_CONVERSATION = "conversation"
        const val ROUTE_SETTINGS = "settings"
    }
}
