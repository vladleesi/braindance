// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.navigation

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppLinkTest {
    private val home = BottomBarRoute.HomeRoute
    private val tabs: Set<NavKey> = BottomBarRoute.routes.toSet()

    @Test
    fun linksToTheWebAppOpenTheSameScreenAsInABrowser() {
        assertEquals(GameDetailsRoute(42), appLinkRoute("https://app.example.com/games/42", ORIGIN))
        assertEquals(GameDetailsRoute(42), appLinkRoute("https://app.example.com/game/42", ORIGIN))
        assertEquals(GiveawayDetailsRoute(7), appLinkRoute("https://app.example.com/giveaway/7", ORIGIN))
        assertEquals(CompilationRoute(Compilation.Popular), appLinkRoute("https://app.example.com/popular", ORIGIN))
        assertEquals(CompilationRoute(Compilation.AllTime), appLinkRoute("https://app.example.com/all-time", ORIGIN))
        assertEquals(BottomBarRoute.DiscoverRoute, appLinkRoute("https://app.example.com/discover", ORIGIN))
        assertEquals(home, appLinkRoute("https://app.example.com/", ORIGIN))
        assertEquals(home, appLinkRoute("https://app.example.com", ORIGIN))
    }

    @Test
    fun queriesFragmentsAndLetterCaseOfTheOriginDoNotMatter() {
        assertEquals(GameDetailsRoute(42), appLinkRoute("https://app.example.com/games/42?utm_source=share", ORIGIN))
        assertEquals(GameDetailsRoute(42), appLinkRoute("https://app.example.com/games/42#media", ORIGIN))
        assertEquals(GameDetailsRoute(42), appLinkRoute("HTTPS://App.Example.com/games/42", ORIGIN))
        assertEquals(home, appLinkRoute("https://app.example.com?ref=landing", ORIGIN))
    }

    @Test
    fun linksToOtherSitesOrInsecureOnesAreIgnored() {
        for (url in listOf(
            "http://app.example.com/games/42",
            "braindance://games/42",
            "https://other.example.com/games/42",
            "https://app.example.com.example.com/games/42",
            "https://app.example.com:8443/games/42",
            "https://app.example.com@example.com/games/42",
            "https://user@app.example.com/games/42",
            "https://example.com/https://app.example.com/games/42",
            "javascript:alert(1)",
            "",
        )) {
            assertNull(appLinkRoute(url, ORIGIN), url)
        }
        assertNull(appLinkRoute(null, ORIGIN))
    }

    @Test
    fun invalidOrOutdatedPathsOpenNothing() {
        for (path in listOf("/games/0", "/games/abc", "/games/%34%32", "/GAMES/42", "/games/42/", "/unknown")) {
            assertNull(appLinkRoute("https://app.example.com$path", ORIGIN), path)
        }
        assertNull(appLinkRoute("https://app.example.com/games/" + "1".repeat(3000), ORIGIN))
    }

    @Test
    fun aLaunchLinkOpensOnTopOfTheStartScreenSoBackReturnsHome() {
        val snapshot = applyDeepLink(null, appLinkRoute("https://app.example.com/games/42", ORIGIN), home, tabs)
        assertEquals(home, snapshot?.topLevelRoute)
        assertEquals(listOf(home, GameDetailsRoute(42)), snapshot?.backStack(home))
    }

    @Test
    fun aLaunchWithoutAUsableLinkStartsNormally() {
        assertNull(applyDeepLink(null, appLinkRoute("https://example.com/games/42", ORIGIN), home, tabs))
    }

    @Test
    fun aLinkWhileRunningOpensOnTopOfTheCurrentTabOnce() {
        val navigator = navigator()
        navigator.navigate(BottomBarRoute.LibraryRoute)

        navigator.openLink(GameDetailsRoute(42))
        navigator.openLink(GameDetailsRoute(42))

        assertEquals(BottomBarRoute.LibraryRoute, navigator.state.topLevelRoute)
        assertEquals(
            listOf(BottomBarRoute.LibraryRoute, GameDetailsRoute(42)),
            navigator.state.backStacks
                .getValue(BottomBarRoute.LibraryRoute)
                .toList(),
        )
    }

    @Test
    fun aTabLinkWhileRunningSwitchesToThatTab() {
        val navigator = navigator()

        navigator.openLink(BottomBarRoute.NewsRoute)

        assertEquals(BottomBarRoute.NewsRoute, navigator.state.topLevelRoute)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theInboxKeepsTheNewestLinkUntilTheAppReadsIt() =
        runTest(UnconfinedTestDispatcher()) {
            val inbox = AppLinkInbox()
            inbox.open("https://app.example.com/games/1")
            inbox.open("https://app.example.com/games/2")

            assertEquals("https://app.example.com/games/2", inbox.received.first())

            val received = mutableListOf<String>()
            val collecting = launch { inbox.received.collect(received::add) }
            inbox.open("https://app.example.com/games/3")
            inbox.open("https://app.example.com/games/4")
            collecting.cancel()
            assertEquals(
                listOf("https://app.example.com/games/3", "https://app.example.com/games/4"),
                received,
            )
        }

    private fun navigator() =
        Navigator(
            NavigationState(
                startRoute = home,
                topLevelRoute = mutableStateOf(home),
                backStacks = BottomBarRoute.routes.associateWith { NavBackStack<NavKey>(it) },
            ),
        )

    @Test
    fun linksToAnotherEnvironmentOrWithoutAWebAppOpenNothing() {
        assertNull(
            appLinkRoute("https://app-stage.example.com/games/42", ORIGIN),
            "the store app ignores staging links",
        )
        assertNull(appLinkRoute("https://app.example.com/games/42", ""), "no web app configured")
    }
}

private const val ORIGIN = "https://app.example.com"
