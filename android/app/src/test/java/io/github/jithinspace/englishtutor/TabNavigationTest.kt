package io.github.jithinspace.englishtutor

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestinationBuilder
import androidx.navigation.NavOptions
import androidx.navigation.Navigator
import androidx.navigation.createGraph
import androidx.navigation.testing.TestNavHostController
import io.github.jithinspace.englishtutor.ui.tabs.Tab
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A screen that only exists as a name: enough to follow where navigation goes. */
@Navigator.Name("plain")
private class PlainNavigator : Navigator<NavDestination>() {
    override fun createDestination() = NavDestination(this)

    override fun navigate(
        entries: List<NavBackStackEntry>,
        navOptions: NavOptions?,
        navigatorExtras: Extras?,
    ) {
        entries.forEach { state.push(it) }
    }

    override fun popBackStack(
        popUpTo: NavBackStackEntry,
        savedState: Boolean,
    ) {
        state.pop(popUpTo, savedState)
    }
}

/** Back to Home must work for a new learner, whose first screen (Welcome) is gone from the stack. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabNavigationTest {
    private lateinit var nav: TestNavHostController

    @Before
    fun setUp() {
        nav = TestNavHostController(RuntimeEnvironment.getApplication())
        val plain = PlainNavigator()
        nav.navigatorProvider.addNavigator(plain)
        nav.graph =
            nav.createGraph(startDestination = "welcome") {
                listOf("welcome", Tab.Home.route, Tab.Progress.route, "practice", "settings").forEach {
                    destination(NavDestinationBuilder(plain, it))
                }
            }
        // The way WelcomeScreen leaves: Home replaces everything before it.
        nav.navigate(Tab.Home.route) { popUpTo(nav.graph.id) { inclusive = true } }
    }

    private fun here() = nav.currentDestination?.route

    @Test
    fun `a new learner goes Practice, Summary, Back to Home`() {
        nav.navigate("practice")
        assertEquals("practice", here())

        nav.openTab(Tab.Home)

        assertEquals(Tab.Home.route, here())
    }

    @Test
    fun `Settings Save returns to Home`() {
        nav.openSettings()
        assertEquals("settings", here())

        nav.openTab(Tab.Home)

        assertEquals(Tab.Home.route, here())
    }

    @Test
    fun `the Progress link and back to Home both work`() {
        nav.navigate("practice")

        nav.openTab(Tab.Progress)
        assertEquals(Tab.Progress.route, here())

        nav.openTab(Tab.Home)
        assertEquals(Tab.Home.route, here())
    }
}
