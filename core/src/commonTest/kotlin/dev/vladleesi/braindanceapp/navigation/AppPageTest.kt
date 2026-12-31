// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.navigation.routes.SettingsSection
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The route table that the browser, Android, and iOS all read addresses with. It runs on every platform, so each one
 * reads an address the same way. RouteSourcesTest compares it with the web app's routes and the Android app links.
 */
class AppPageTest {
    private val origin = "https://app.example.test"

    private val pages =
        listOf(
            AppPage.Home,
            AppPage.Discover,
            AppPage.Releases,
            AppPage.News,
            AppPage.LibraryList(LIST_ID),
            AppPage.Settings(),
            AppPage.Settings(SettingsSection.Profile),
            AppPage.Settings(SettingsSection.Security),
            AppPage.Settings(SettingsSection.Appearance),
            AppPage.User("ann_plays"),
            AppPage.User("Ann_Plays", UserSection.Games),
            AppPage.User("ann_plays", UserSection.Wishlist),
            AppPage.User("ann_plays", UserSection.Lists),
            AppPage.User("ann_plays", UserSection.Lists, LIST_ID),
            AppPage.SignIn,
            AppPage.Events(),
            AppPage.Events(1),
            AppPage.Game(7),
            AppPage.Game(Int.MAX_VALUE),
            AppPage.Giveaway(12),
            AppPage.About,
            AppPage.Changelog(),
            AppPage.Changelog("0.39.0"),
            AppPage.Roadmap,
            AppPage.Links,
            AppPage.LibraryImport,
        ) + Compilation.entries.map(AppPage::List) + LibrarySection.entries.map { AppPage.Library(it) }

    @Test
    fun everyPageIsReadBackFromItsAddressAndItsLink() {
        for (page in pages) {
            assertEquals(page, webPathToPage(page.toWebPath()), page.toWebPath())
            assertEquals(origin + page.toWebPath(), page.shareUrl(origin))
            assertEquals(page, appLinkPage(page.shareUrl(origin), origin))
        }
    }

    @Test
    fun popularOfAllTimeHasItsOwnAddress() {
        assertEquals("/all-time", AppPage.List(Compilation.AllTime).toWebPath())
        assertEquals(AppPage.List(Compilation.AllTime), webPathToPage("/all-time"))
        assertEquals(origin + "/all-time", AppPage.List(Compilation.AllTime).shareUrl(origin))
        assertNull(webPathToPage("/all-time/"))
        assertNull(webPathToPage("/alltime"))
    }

    @Test
    fun aReleaseIsReadOnlyByAVersionOfThreeNumbersWithoutLeadingZeros() {
        assertEquals("/changelog", AppPage.Changelog().toWebPath())
        assertEquals("/changelog/0.39.0", AppPage.Changelog("0.39.0").toWebPath())
        assertEquals(AppPage.Changelog("10.0.12"), webPathToPage("/changelog/10.0.12"))
        for (
        path in
        listOf(
            "/changelog/",
            "/changelog/0.39",
            "/changelog/0.39.0.1",
            "/changelog/v0.39.0",
            "/changelog/0.039.0",
            "/changelog/0.39.0/",
            "/changelog/0.39.0-beta",
            "/changelog/12345.0.0",
            "/changelog/0.39.0/notes",
        )
        ) {
            assertNull(webPathToPage(path), path)
            assertNull(appLinkPage(origin + path, origin), path)
        }
    }

    @Test
    fun everyPartOfTheLibraryHasItsOwnAddressAndAListIsReadOnlyByACanonicalUuid() {
        assertEquals("/library", AppPage.Library().toWebPath())
        assertEquals("/library/import", AppPage.LibraryImport.toWebPath())
        assertEquals("/library/paused", AppPage.Library(LibrarySection.Paused).toWebPath())
        assertEquals(AppPage.Library(LibrarySection.Lists), webPathToPage("/library/lists"))
        assertEquals("/lists/$LIST_ID", AppPage.LibraryList(LIST_ID).toWebPath())
        assertEquals(AppPage.LibraryList(LIST_ID), webPathToPage("/lists/$LIST_ID"))
        for (
        path in
        listOf(
            "/lists",
            "/lists/",
            "/lists/abc",
            "/lists/${LIST_ID.uppercase()}",
            "/lists/00000000-0000-0000-0000-000000000000",
            "/lists/$LIST_ID/",
            "/lists/${LIST_ID.dropLast(1)}",
            "/library/other",
            "/library/lists/$LIST_ID",
            "/library/Playing",
        )
        ) {
            assertNull(webPathToPage(path), path)
            assertNull(appLinkPage(origin + path, origin), path)
        }
    }

    @Test
    fun settingsAndItsPartsHaveTheirOwnAddressesAndTheEarlierPagesOpenThem() {
        assertEquals("/settings", AppPage.Settings().toWebPath())
        assertEquals("/settings/profile", AppPage.Settings(SettingsSection.Profile).toWebPath())
        assertEquals("/settings/security", AppPage.Settings(SettingsSection.Security).toWebPath())
        assertEquals("/settings/appearance", AppPage.Settings(SettingsSection.Appearance).toWebPath())
        // The pages Settings replaced still open it, and a page is only ever written with its current address.
        assertEquals(AppPage.Settings(), webPathToPage("/profile"))
        assertEquals(AppPage.Settings(SettingsSection.Security), webPathToPage("/account"))
        assertEquals(AppPage.Settings(), appLinkPage(origin + "/profile", origin))
        assertEquals(AppPage.Settings(SettingsSection.Security), appLinkPage(origin + "/account?linked=google", origin))
        assertEquals("$origin/settings", AppPage.Settings().shareUrl(origin))
        for (
        path in
        listOf(
            "/settings/",
            "/settings/profile/",
            "/settings/Profile",
            "/settings/other",
            "/settings/security/x",
            "/settingsx",
            "/profile/",
            "/account/x",
        )
        ) {
            assertNull(webPathToPage(path), path)
            assertNull(appLinkPage(origin + path, origin), path)
        }
    }

    @Test
    fun anIdOtherAppsWouldNotOpenOpensNothing() {
        // The web app answers each of these with its 404, so an app link must not open a page for them either.
        for (path in listOf("/games/007", "/games/٣", "/games/١٢", "/events/１", "/giveaway/0012", "/game/07")) {
            assertNull(webPathToPage(path), path)
            assertNull(appLinkPage(origin + path, origin), path)
        }
        assertEquals(AppPage.Game(7), webPathToPage("/games/7"))
        assertEquals(AppPage.Game(1942), webPathToPage("/game/1942"))
        assertNull(webPathToPage("/games/2147483648"))
        assertNull(webPathToPage("/games/10000000000"))
        assertNull(AppPage.Game(0).shareUrl(origin), "no link for an ID no page opens")
    }

    @Test
    fun anyAddressThatOpensAPageIsThatPagesOwnAddress() {
        val random = Random(SEED)
        repeat(ATTEMPTS) {
            val path = randomPath(random)
            val page = webPathToPage(path)
            val message = "seed $SEED, path \"$path\" opened $page"
            if (page != null) {
                val canonical = page.toWebPath()
                assertTrue(path == canonical || path.replaceFirst("/game/", "/games/") == canonical, message)
            }
            // A link is read like the address, without its query and fragment.
            val linkPath = path.substringBefore('?').substringBefore('#')
            assertEquals(webPathToPage(linkPath), appLinkPage(origin + path, origin), message)
        }
    }

    @Test
    fun aProfileIsReadFromItsHandleAndItsPartsAndNothingElse() {
        assertEquals(AppPage.User("ann_plays"), webPathToPage("/u/ann_plays"))
        // The letter case stays as the link wrote it. The profile is the same in any case.
        assertEquals(AppPage.User("Ann_Plays"), webPathToPage("/u/Ann_Plays"))
        assertEquals("/u/Ann_Plays", AppPage.User("Ann_Plays").toWebPath())
        assertEquals(AppPage.User("ann_plays", UserSection.Games), webPathToPage("/u/ann_plays/games"))
        assertEquals(
            AppPage.User("ann_plays", UserSection.Lists, LIST_ID),
            webPathToPage("/u/ann_plays/lists/$LIST_ID"),
        )
        for (
        path in
        listOf(
            "/u",
            "/u/",
            "/u/ab",
            "/u/${"a".repeat(31)}",
            "/u/ann-plays",
            "/u/ann.plays",
            "/u/ann%2Fx",
            "/u/ann_plays/",
            "/u/ann_plays/other",
            "/u/ann_plays/Games",
            "/u/ann_plays/games/$LIST_ID",
            "/u/ann_plays/lists/",
            "/u/ann_plays/lists/${LIST_ID.uppercase()}",
            "/u/ann_plays/lists/00000000-0000-0000-0000-000000000000",
            "/u/ann_plays/lists/$LIST_ID/",
            "/u/ann_plays/lists/$LIST_ID/games",
            "/u/\u0430nn_plays",
            "/U/ann_plays",
        )
        ) {
            assertNull(webPathToPage(path), path)
        }
    }

    @Test
    fun aListLinkNeedsItsListsPartAndAValidId() {
        // A page the table could not read back has no link: a broken link is never shared.
        assertNull(AppPage.User("ann_plays", UserSection.Games, LIST_ID).shareUrl(origin))
        assertNull(AppPage.User("ann_plays", UserSection.Lists, "not-an-id").shareUrl(origin))
        assertNull(AppPage.User("an", UserSection.Overview).shareUrl(origin))
        assertEquals(
            "$origin/u/ann_plays/lists/$LIST_ID",
            AppPage.User("ann_plays", UserSection.Lists, LIST_ID).shareUrl(origin),
        )
    }

    @Test
    fun aPublicListOpensByItsWholeIdOrByTheFirstEightCharactersOfIt() {
        val short = LIST_ID.take(8)
        assertEquals(AppPage.User("ann_plays", UserSection.Lists, short), webPathToPage("/u/ann_plays/lists/$short"))
        assertEquals("/u/ann_plays/lists/$short", AppPage.User("ann_plays", UserSection.Lists, short).toWebPath())
        assertEquals(
            "$origin/u/ann_plays/lists/$short",
            AppPage.User("ann_plays", UserSection.Lists, short).shareUrl(origin),
        )
        assertEquals(
            AppPage.User("ann_plays", UserSection.Lists, short),
            appLinkPage("$origin/u/ann_plays/lists/$short", origin),
        )
        // Eight zeros are an ordinary start. Only the whole nil ID names nothing.
        assertEquals(
            AppPage.User("ann_plays", UserSection.Lists, "00000000"),
            webPathToPage("/u/ann_plays/lists/00000000"),
        )
        assertNull(webPathToPage("/u/ann_plays/lists/00000000-0000-0000-0000-000000000000"))
    }

    @Test
    fun theFirstEightCharactersOpenNothingButAPublicList() {
        val short = LIST_ID.take(8)
        for (path in listOf(
            "/lists/$short",
            "/lists/00000000",
            "/lists/$short/games",
            "/games/$short",
            "/u/ann_plays/games/$short",
            "/u/ann_plays/wishlist/$short",
            "/u/ann_plays/$short",
            "/u/ann_plays/lists/${short.uppercase()}",
            "/u/ann_plays/lists/${short.dropLast(1)}",
            "/u/ann_plays/lists/${LIST_ID.take(9)}",
            "/u/ann_plays/lists/${LIST_ID.take(13)}",
            "/u/ann_plays/lists/${LIST_ID.take(35)}",
            "/u/ann_plays/lists/$short/",
            "/u/ann_plays/lists/$short.",
            "/u/ann_plays/lists/$short-",
            "/u/ann_plays/lists/${LIST_ID.replace("-", "")}",
            "/u/ann_plays/lists/${short.dropLast(1)}g",
            "/u/ann_plays/lists/\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0660",
            "/u/ann_plays/lists/\uFF10\uFF10\uFF10\uFF10\uFF10\uFF10\uFF10\uFF10",
        )) {
            assertNull(webPathToPage(path), path)
            assertNull(appLinkPage(origin + path, origin), path)
        }
        assertNull(AppPage.LibraryList(short).shareUrl(origin), "a player's own list never takes 8 characters")
        assertNull(AppPage.User("ann_plays", UserSection.Games, short).shareUrl(origin))
        assertNull(AppPage.User("ann_plays", UserSection.Lists, short.uppercase()).shareUrl(origin))
    }

    /** An address built from route prefixes and pieces of IDs, valid or not, so a good share of them open a page. */
    private fun randomPath(random: Random): String =
        buildString {
            append(prefixes.random(random))
            repeat(random.nextInt(0, 12)) { append(idParts.random(random)) }
            if (random.nextInt(8) == 0) append(idParts.random(random).ifEmpty { "/" })
        }

    private companion object {
        const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
        const val SEED = 20261208
        const val ATTEMPTS = 3000
        val prefixes =
            listOf(
                "/games/",
                "/game/",
                "/events/",
                "/giveaway/",
                "/events",
                "/",
                "/popular",
                "/Games/",
                "//games/",
                "/u/",
            )
        val idParts =
            listOf(
                "0",
                "1",
                "2",
                "7",
                "9",
                "4",
                "٣",
                "１",
                "０",
                "+",
                "-",
                ".",
                "/",
                "%",
                "e",
                "x",
                " ",
                "?",
                "#",
                "",
            )
    }
}
