// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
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
        assertEquals(home, appLinkRoute("https://app.example.com?ref=newsletter", ORIGIN))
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

    private val listId = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
    private val otherListId = "9c0d1e2f-3a4b-4c5d-8e6f-0a1b2c3d4e5f"

    @Test
    fun aListAddressOpensTheListPageAndTheRouteGivesTheAddressBack() {
        val route = appLinkRoute("https://app.example.com/lists/$listId", ORIGIN)

        assertEquals(LibraryListRoute(listId), route)
        assertEquals(AppPage.LibraryList(listId), route?.toAppPage())
        assertEquals(LibraryListRoute(listId), AppPage.LibraryList(listId).toRoute())
        assertEquals("/lists/$listId", route?.toWebPath())
    }

    @Test
    fun aProfileAddressOpensTheProfileRouteAndAnythingThatIsNoProfileOpensNothing() {
        val route = appLinkRoute("https://app.example.com/u/Ann_Plays/lists/$listId", ORIGIN)

        assertEquals(UserRoute("Ann_Plays", UserSection.Lists, listId), route)
        assertEquals("/u/Ann_Plays/lists/$listId", route?.toWebPath())
        assertEquals(
            UserRoute("ann_plays", UserSection.Wishlist),
            appLinkRoute("https://app.example.com/u/ann_plays/wishlist", ORIGIN),
        )
        for (path in listOf(
            "/u",
            "/u/",
            "/u/ab",
            "/u/ann_plays/",
            "/u/ann-plays",
            "/u/ann_plays/other",
            "/ux/ann_plays",
        )) {
            assertNull(appLinkRoute("https://app.example.com$path", ORIGIN), path)
        }
    }

    @Test
    fun aProfilesListOpensByItsFirstEightCharactersAndAPlayersOwnListNeverDoes() {
        val short = listId.take(8)
        val route = appLinkRoute("https://app.example.com/u/Ann_Plays/lists/$short", ORIGIN)

        assertEquals(UserRoute("Ann_Plays", UserSection.Lists, short), route)
        assertEquals("/u/Ann_Plays/lists/$short", route?.toWebPath())
        assertEquals(
            UserRoute("ann", UserSection.Lists, "00000000"),
            appLinkRoute("https://app.example.com/u/ann/lists/00000000", ORIGIN),
        )
        for (path in listOf(
            "/lists/$short",
            "/lists/00000000",
            "/u/ann/lists/${short.uppercase()}",
            "/u/ann/lists/${short.dropLast(1)}",
            "/u/ann/lists/$short/",
            "/u/ann/games/$short",
        )) {
            assertNull(appLinkRoute("https://app.example.com$path", ORIGIN), path)
        }
    }

    @Test
    fun sectionAddressesOpenTheLibraryRootWhoseAddressIsTheLibrary() {
        for (path in listOf("/library", "/library/wishlist", "/library/lists", "/library/dropped")) {
            assertEquals(BottomBarRoute.LibraryRoute, appLinkRoute("https://app.example.com$path", ORIGIN), path)
        }
        assertEquals(AppPage.Library(), BottomBarRoute.LibraryRoute.toAppPage())
    }

    @Test
    fun aLinkToAPageOnlyTheWebAppDrawsOpensNothing() {
        for (path in listOf("/about", "/changelog", "/changelog/0.39.0", "/roadmap", "/links")) {
            assertNull(appLinkRoute("https://app.example.com$path", ORIGIN), path)
        }
    }

    @Test
    fun aBadListAddressOpensNothing() {
        for (path in listOf("/lists/ABC", "/lists/${listId.uppercase()}", "/lists/", "/lists", "/lists/$listId/x")) {
            assertNull(appLinkRoute("https://app.example.com$path", ORIGIN), path)
        }
    }

    @Test
    fun aLaunchOnAListAddressOpensItOnTopOfTheStartScreen() {
        val snapshot =
            applyDeepLink(null, appLinkRoute("https://app.example.com/lists/$listId", ORIGIN), home, tabs)

        assertEquals(home, snapshot?.topLevelRoute)
        assertEquals(listOf(home, LibraryListRoute(listId)), snapshot?.backStack(home))
    }

    @Test
    fun aListAddressWhileRunningOpensOnTopOfTheCurrentTabAndRepeatsAreNoOps() {
        val navigator = navigator()
        navigator.navigate(BottomBarRoute.LibraryRoute)

        navigator.openLink(LibraryListRoute(listId))
        navigator.openLink(LibraryListRoute(listId))
        navigator.openLink(LibraryListRoute(otherListId))

        assertEquals(
            listOf(BottomBarRoute.LibraryRoute, LibraryListRoute(listId), LibraryListRoute(otherListId)),
            navigator.state.backStacks
                .getValue(BottomBarRoute.LibraryRoute)
                .toList(),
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
