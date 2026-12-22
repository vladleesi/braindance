// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.navigation

import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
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
            AppPage.Profile,
            AppPage.SignIn,
            AppPage.Account,
            AppPage.Events(),
            AppPage.Events(1),
            AppPage.Game(7),
            AppPage.Game(Int.MAX_VALUE),
            AppPage.Giveaway(12),
            AppPage.About,
            AppPage.Changelog(),
            AppPage.Changelog("0.39.0"),
            AppPage.Roadmap,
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
            listOf("/games/", "/game/", "/events/", "/giveaway/", "/events", "/", "/popular", "/Games/", "//games/")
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
