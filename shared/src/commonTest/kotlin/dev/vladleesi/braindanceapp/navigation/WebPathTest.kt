// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routes.AccountRoute
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SettingsProfileRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * The address of a route, as share links write it: through the page it shows ([toAppPage]) to that page's path. Equal
 * routes always produce the same path, and unknown routes map to Home.
 */
internal fun NavKey.toWebPath(): String = toAppPage()?.toWebPath() ?: "/"

/** The route at an address, as app links read it, or null for an address this app does not serve. */
internal fun webPathToRoute(path: String?): NavKey? = webPathToPage(path)?.toRoute()

class WebPathTest {
    private val tabs: Set<NavKey> = BottomBarRoute.routes.toSet()
    private val home = BottomBarRoute.HomeRoute

    @Test
    fun everyRouteRoundTripsThroughItsPath() {
        val compilations = Compilation.entries.map(::CompilationRoute)
        val routes =
            buildList<NavKey> {
                addAll(tabs)
                add(ProfileRoute)
                add(SettingsProfileRoute)
                add(AccountRoute)
                add(GameDetailsRoute(42))
                add(GiveawayDetailsRoute(7))
                addAll(compilations)
            }
        for (route in routes) {
            assertEquals(route, webPathToRoute(route.toWebPath()), route.toWebPath())
        }
        assertEquals(
            listOf("/popular", "/anticipated", "/giveaways", "/all-time"),
            compilations.map { it.toWebPath() },
        )
        assertEquals(
            listOf("/", "/discover", "/releases", "/news", "/library", "/settings"),
            (BottomBarRoute.routes + ProfileRoute).map { it.toWebPath() },
        )
        assertEquals(EventsRoute(), webPathToRoute("/events"))
        assertEquals(EventsRoute(17), webPathToRoute(EventsRoute(17).toWebPath()))
        assertEquals("/games/42", GameDetailsRoute(42).toWebPath())
        assertEquals("/giveaway/7", GiveawayDetailsRoute(7).toWebPath())
    }

    @Test
    fun legacyGameLinksStillOpenTheGame() {
        assertEquals(GameDetailsRoute(42), webPathToRoute("/game/42"))
    }

    @Test
    fun unknownOrInvalidAddressesAreRejected() {
        for (path in listOf(
            "/search",
            "/collections",
            "/games/0",
            "/games/-1",
            "/games/abc",
            "/games/",
            "/games/42/x",
            "/game/0",
            "/game/abc",
            "/giveaway/1e3",
            "/unknown",
        )) {
            assertNull(webPathToRoute(path), path)
        }
        assertEquals(home, webPathToRoute(null))
        assertEquals(home, webPathToRoute(""))
    }

    @Test
    fun aReloadKeepsTheRestoredNavigation() {
        val restored = NavigationSnapshot(NavigationSnapshot.VERSION, home, listOf(listOf(home, GameDetailsRoute(1))))
        assertSame(restored, applyDeepLink(restored, GameDetailsRoute(1), home, tabs))
        assertSame(restored, applyDeepLink(restored, null, home, tabs))
    }

    @Test
    fun aReloadKeepsAPageSwitchedToAnotherVersion() {
        val switched = GameDetailsRoute(1).withVersion(2)
        val restored = NavigationSnapshot(NavigationSnapshot.VERSION, home, listOf(listOf(home, switched)))
        assertSame(restored, applyDeepLink(restored, webPathToRoute(switched.toWebPath()), home, tabs))
    }

    @Test
    fun aLinkedDetailScreenOpensOnTopOfTheCurrentTab() {
        val restored = NavigationSnapshot(NavigationSnapshot.VERSION, home, listOf(listOf(home)))
        val linked = applyDeepLink(restored, GiveawayDetailsRoute(9), home, tabs)
        assertEquals(listOf(home, GiveawayDetailsRoute(9)), linked?.backStack(home))

        val fresh = applyDeepLink(null, GameDetailsRoute(5), home, tabs)
        assertEquals(home, fresh?.topLevelRoute)
        assertEquals(listOf(home, GameDetailsRoute(5)), fresh?.backStack(home))
    }

    @Test
    fun aLinkedTabOpensThatTab() {
        val linked = applyDeepLink(null, BottomBarRoute.LibraryRoute, home, tabs)
        assertEquals(BottomBarRoute.LibraryRoute, linked?.topLevelRoute)
        assertEquals(listOf(BottomBarRoute.LibraryRoute), linked?.backStack(BottomBarRoute.LibraryRoute))
    }

    @Test
    fun aLinkedProfileOpensOnTopOfTheCurrentTab() {
        val restored =
            NavigationSnapshot(
                NavigationSnapshot.VERSION,
                BottomBarRoute.NewsRoute,
                listOf(listOf(home), listOf(BottomBarRoute.NewsRoute)),
            )
        val linked = applyDeepLink(restored, webPathToRoute("/profile"), home, tabs)
        assertEquals(BottomBarRoute.NewsRoute, linked?.topLevelRoute)
        assertEquals(listOf(BottomBarRoute.NewsRoute, ProfileRoute), linked?.backStack(BottomBarRoute.NewsRoute))
    }

    @Test
    fun aLinkedProfileOpenInAnotherTabMovesToTheCurrentTab() {
        val restored =
            NavigationSnapshot(
                NavigationSnapshot.VERSION,
                BottomBarRoute.NewsRoute,
                listOf(listOf(home, ProfileRoute), listOf(BottomBarRoute.NewsRoute)),
            )
        val linked = applyDeepLink(restored, ProfileRoute, home, tabs)
        assertEquals(listOf<NavKey>(home), linked?.backStack(home))
        assertEquals(listOf(BottomBarRoute.NewsRoute, ProfileRoute), linked?.backStack(BottomBarRoute.NewsRoute))
    }

    @Test
    fun aTabAddressOpensThatTabAtItsRoot() {
        val restored = NavigationSnapshot(NavigationSnapshot.VERSION, home, listOf(listOf(home, GameDetailsRoute(1))))
        val linked = applyDeepLink(restored, home, home, tabs)
        assertEquals(listOf<NavKey>(home), linked?.backStack(home))
    }
}
