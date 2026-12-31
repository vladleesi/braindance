// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.navigation.routes.SettingsSection
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.navigation.webPathToPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class CountedPageTest {
    private val listId = "9b2e7c1a-4d5f-4a60-8b1c-2f3e4d5c6b7a"

    /** What an address is counted as: its name and its path. */
    private fun counted(address: String): Pair<String, String> {
        val page = assertNotNull(webPathToPage(address), address)
        return page.countedName to page.countedPath()
    }

    @Test
    fun everyFixedPageIsCountedUnderItsNameAndOwnAddress() {
        val fixed =
            mapOf(
                "/" to "Home",
                "/discover" to "Discover",
                "/releases" to "Releases",
                "/news" to "News",
                "/popular" to "Popular",
                "/anticipated" to "Anticipated",
                "/giveaways" to "Giveaways",
                "/all-time" to "AllTime",
                "/events" to "Events",
                "/about" to "About",
                "/roadmap" to "Roadmap",
                "/links" to "Links",
                "/sign-in" to "SignIn",
                "/changelog" to "Changelog",
                "/changelog/0.41.0" to "Changelog",
                "/settings" to "Settings",
                "/settings/security" to "Settings",
                "/settings/profile" to "Settings",
                "/settings/appearance" to "Settings",
                "/library" to "Library",
                "/library/wishlist" to "Library",
                "/library/lists" to "Library",
                "/library/import" to "LibraryImport",
            )
        for ((address, name) in fixed) assertEquals(name to address, counted(address), address)
    }

    @Test
    fun aCatalogueIdIsPublicAndStays() {
        assertEquals("Game" to "/games/1942", counted("/games/1942"))
        assertEquals("Event" to "/events/17", counted("/events/17"))
        assertEquals("Giveaway" to "/giveaway/5", counted("/giveaway/5"))
    }

    @Test
    fun anOldAddressIsCountedAsThePageItBecomes() {
        assertEquals("Game" to "/games/1942", counted("/game/1942"))
        assertEquals("Settings" to "/settings", counted("/profile"))
        assertEquals("Settings" to "/settings/security", counted("/account"))
    }

    @Test
    fun aListNeverLeavesWithItsId() {
        assertEquals("LibraryList" to "/lists/:id", counted("/lists/$listId"))
    }

    @Test
    fun aProfileNeverLeavesWithItsUsernameOrListId() {
        assertEquals("User" to "/u/:handle", counted("/u/ann"))
        assertEquals("User" to "/u/:handle/games", counted("/u/ann/games"))
        assertEquals("User" to "/u/:handle/wishlist", counted("/u/ann/wishlist"))
        assertEquals("User" to "/u/:handle/lists", counted("/u/ann/lists"))
        assertEquals("User" to "/u/:handle/lists/:id", counted("/u/ann/lists/$listId"))
        assertEquals("User" to "/u/:handle/lists/:id", counted("/u/ann/lists/${listId.take(8)}"))
    }

    @Test
    fun aUsernameThatLooksLikeAPartOfTheAddressCannotConfuseTheNames() {
        for (handle in listOf("uuu", "lists", "games", "wishlist", "library", "settings")) {
            val (name, path) = counted("/u/$handle/lists")
            assertEquals("User", name, handle)
            assertEquals("/u/:handle/lists", path, handle)
            assertEquals("/u/:handle", counted("/u/$handle").second, handle)
        }
    }

    @Test
    fun noCountedAddressHoldsAUuidOrTheUsername() {
        val pages =
            listOf(
                AppPage.LibraryList(listId),
                AppPage.User("secretname", UserSection.Lists, listId),
                AppPage.User("secretname", UserSection.Lists, listId.take(8)),
                AppPage.User("secretname", UserSection.Games),
                AppPage.User("secretname"),
            )
        for (page in pages) {
            val path = page.countedPath()
            assertFalse(listId in path, path)
            assertFalse(listId.take(8) in path, path)
            assertFalse("secretname" in path, path)
        }
    }

    @Test
    fun theNamesAreLiteralsForEveryKindOfPage() {
        val names =
            listOf(
                AppPage.Home,
                AppPage.Discover,
                AppPage.Releases,
                AppPage.News,
                AppPage.SignIn,
                AppPage.About,
                AppPage.Roadmap,
                AppPage.Links,
                AppPage.Library(LibrarySection.Playing),
                AppPage.LibraryList(listId),
                AppPage.Settings(SettingsSection.Profile),
                AppPage.User("ann"),
                AppPage.List(Compilation.Popular),
                AppPage.Events(),
                AppPage.Events(3),
                AppPage.Game(1),
                AppPage.Giveaway(1),
                AppPage.Changelog(),
            ).map { it.countedName }
        assertEquals(
            listOf(
                "Home",
                "Discover",
                "Releases",
                "News",
                "SignIn",
                "About",
                "Roadmap",
                "Links",
                "Library",
                "LibraryList",
                "Settings",
                "User",
                "Popular",
                "Events",
                "Event",
                "Game",
                "Giveaway",
                "Changelog",
            ),
            names,
        )
    }
}
