// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val LIST_ID = "023d5693-5992-432a-9e19-5ad39c7a76fc"

// Real answers of the backend (contract 1.4.0), recorded from synthetic data.
private const val OVERVIEW =
    "{\"handle\":\"Ann_Plays\",\"display_name\":\"Ann\",\"bio\":\"RPGs mostly.\\n" +
        "Slow games too.\",\"joined\":\"2026-12\",\"games\":{\"counts\":{\"total\":6," +
        "\"backlog\":1,\"playing\":2,\"paused\":1,\"completed\":1,\"dropped\":1},\"pl" +
        "aying\":[{\"igdb_game_id\":2,\"name\":\"Game 2\",\"cover\":{\"url\":\"//imag" +
        "es.igdb.com/igdb/image/upload/t_thumb/co2.jpg\"},\"release\":{\"date\":\"202" +
        "3-11-14\",\"precision\":\"day\"}},{\"igdb_game_id\":1,\"name\":\"Game 1\",\"" +
        "cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co1.jpg\"},\"" +
        "release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}}],\"completed\":[{" +
        "\"igdb_game_id\":3,\"name\":\"Game 3\",\"cover\":{\"url\":\"//images.igdb.co" +
        "m/igdb/image/upload/t_thumb/co3.jpg\"},\"release\":{\"date\":\"2023-11-14\"," +
        "\"precision\":\"day\"}}]},\"wishlist\":{\"count\":2,\"items\":[{\"igdb_game_" +
        "id\":8,\"name\":\"Game 8\",\"cover\":{\"url\":\"//images.igdb.com/igdb/image" +
        "/upload/t_thumb/co8.jpg\"},\"release\":{\"date\":\"2023-11-14\",\"precision" +
        "\":\"day\"}},{\"igdb_game_id\":7,\"name\":\"Game 7\",\"cover\":{\"url\":\"//" +
        "images.igdb.com/igdb/image/upload/t_thumb/co7.jpg\"},\"release\":{\"date\":" +
        "\"2023-11-14\",\"precision\":\"day\"}}]},\"lists\":{\"count\":1,\"items\":[{" +
        "\"id\":\"023d5693-5992-432a-9e19-5ad39c7a76fc\",\"name\":\"Cozy games\",\"de" +
        "scription\":\"For rainy days\",\"game_count\":2,\"updated_on\":\"2026-12-02" +
        "\",\"covers\":[{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co1.jp" +
        "g\"},{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co3.jpg\"}]}]}}"

private const val GAMES_ONE =
    "{\"items\":[{\"igdb_game_id\":6,\"status\":\"dropped\",\"name\":\"Game 6\"," +
        "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co6.jpg\"}," +
        "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}},{\"igdb_game_id" +
        "\":5,\"status\":\"paused\",\"name\":\"Game 5\",\"cover\":{\"url\":\"//images" +
        ".igdb.com/igdb/image/upload/t_thumb/co5.jpg\"},\"release\":{\"date\":\"2023-" +
        "11-14\",\"precision\":\"day\"}}],\"total\":6,\"next_cursor\":\"Z1neBdpgVI5GL" +
        "OMN7jAx1nqVb9lf8HnFly_JOS0bMJdJI6tC85xnKq5GVNM\"}"

private const val GAMES_TWO =
    "{\"items\":[{\"igdb_game_id\":4,\"status\":\"backlog\",\"name\":\"Game 4\"," +
        "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co4.jpg\"}," +
        "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}},{\"igdb_game_id" +
        "\":3,\"status\":\"completed\",\"name\":\"Game 3\",\"cover\":{\"url\":\"//ima" +
        "ges.igdb.com/igdb/image/upload/t_thumb/co3.jpg\"},\"release\":{\"date\":\"20" +
        "23-11-14\",\"precision\":\"day\"}}],\"total\":6,\"next_cursor\":\"AUD6mURmu4" +
        "1DeWutn9YwJaQppqbsOEjzKWW6L341eyiGCyIun4fcrhqvA5w\"}"

private const val LIST =
    "{\"list\":{\"id\":\"023d5693-5992-432a-9e19-5ad39c7a76fc\",\"name\":\"Cozy g" +
        "ames\",\"description\":\"For rainy days\",\"game_count\":2,\"updated_on\":\"" +
        "2026-12-02\"},\"items\":[{\"igdb_game_id\":1,\"name\":\"Game 1\",\"cover\":{" +
        "\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co1.jpg\"},\"release\"" +
        ":{\"date\":\"2023-11-14\",\"precision\":\"day\"}},{\"igdb_game_id\":3,\"name" +
        "\":\"Game 3\",\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thu" +
        "mb/co3.jpg\"},\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}}]," +
        "\"total\":2,\"next_cursor\":null}"

private const val NOT_FOUND =
    "{\"error\":{\"code\":\"not_found\",\"message\":\"Not found\",\"request_id\":" +
        "\"r\"}}"

/** Public profiles through the facade: the addresses, the views the page draws, and what it asks the API. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ProfileFacadeTest : FacadeTest() {
    private val routes = Routes()

    private fun profileApp() =
        app { request ->
            val path = request.url.encodedPath
            when {
                path == "/v1/profiles/ann_plays" -> json(OVERVIEW)
                path == "/v1/profiles/ann_plays/games" ->
                    json(if (request.url.parameters["cursor"] == null) GAMES_ONE else GAMES_TWO)
                path == "/v1/profiles/ann_plays/lists/$LIST_ID" -> json(LIST)
                path.startsWith("/v1/profiles/") -> json(NOT_FOUND, HttpStatusCode.NotFound)
                else -> failure(HttpStatusCode.NotFound)
            }
        }

    @Test
    fun theProfileAddressesResolveAndAreWrittenBackFromTheTable() {
        for (
        path in
        listOf(
            "/u/ann_plays",
            "/u/Ann_Plays/games",
            "/u/ann_plays/wishlist",
            "/u/ann_plays/lists",
            "/u/ann_plays/lists/$LIST_ID",
            "/u/ann_plays/lists/${LIST_ID.take(8)}",
        )
        ) {
            val page = routes.resolve(path) ?: error("unresolved $path")
            assertEquals(PageKind.User, page.kind)
            assertEquals(path, routes.canonicalPath(page), path)
        }
        assertEquals("Ann_Plays", routes.resolve("/u/Ann_Plays")?.handle)
        assertEquals(UserPart.Lists, routes.resolve("/u/ann_plays/lists/$LIST_ID")?.userPart)
        assertEquals(LIST_ID, routes.resolve("/u/ann_plays/lists/$LIST_ID")?.listId)
        assertEquals("/u/ann_plays/games", routes.userPart("ann_plays", UserPart.Games))
        assertEquals("/u/ann_plays/lists/$LIST_ID", routes.userList("ann_plays", LIST_ID))
    }

    @Test
    fun anAddressThatIsNoProfileIsNoPageAndNoLinkIsBuiltForIt() {
        for (path in listOf("/u", "/u/", "/u/ab", "/u/ann-plays", "/u/ann_plays/other")) {
            assertNull(routes.resolve(path), path)
        }
        assertEquals("/", routes.user("a"), "a value that is not a username is not an address")
        assertEquals("/", routes.userList("ann_plays", "not-an-id"))
    }

    @Test
    fun aProfileScreenIsOnlyOpenedForAnAddressTheTableReads() {
        val app = profileApp()
        assertFailsWith<IllegalArgumentException> { app.openUser("../me", UserPart.Overview, null) }
        assertFailsWith<IllegalArgumentException> { app.openUser("ann_plays", UserPart.Games, LIST_ID) }
    }

    @Test
    fun theOverviewReachesThePageAsTextAndAsLinksAndAsksNothingElse() =
        runFacadeTest {
            val screen = profileApp().openUser("ann_plays", UserPart.Overview, null)
            advanceUntilIdle()

            val view = screen.state.get()
            assertEquals(UserPhase.Ready, view.phase)
            assertEquals("Ann", view.name)
            assertEquals("Ann_Plays", view.handle)
            assertEquals("December 2026", view.joinedText)
            assertEquals("6", view.gamesCountText)
            assertEquals("/u/Ann_Plays/lists/$LIST_ID", view.lists.single().path)
            assertEquals("/games/2", view.playing.first().path)
            assertEquals(listOf("GET /v1/profiles/ann_plays"), requests, "no account request for a visitor")
            assertTrue(view.shareUrl?.endsWith("/u/Ann_Plays") == true)
        }

    @Test
    fun aListOpenedByItsFirstEightCharactersKeepsThatAddressAndSharesWhatItsFirstPageNamed() =
        runFacadeTest {
            val short = LIST_ID.take(8)
            val named = LIST.replace("\"2026-12-02\"}", "\"2026-12-02\",\"short_id\":\"$short\"}")
            val app =
                app { request ->
                    when (request.url.encodedPath) {
                        "/v1/profiles/ann_plays" -> json(OVERVIEW)
                        "/v1/profiles/ann_plays/lists/$short" -> json(named)
                        else -> json(NOT_FOUND, HttpStatusCode.NotFound)
                    }
                }
            assertEquals(short, routes.resolve("/u/ann_plays/lists/$short")?.listId)
            val screen = app.openUser("ann_plays", UserPart.Lists, short)
            assertNull(screen.state.get().shareUrl, "no link before the list's first page is read")
            advanceUntilIdle()

            val view = screen.state.get()
            assertEquals(UserListPhase.Shown, view.listPhase)
            assertTrue(view.shareUrl?.endsWith("/u/Ann_Plays/lists/$short") == true, "${view.shareUrl}")
            assertEquals(
                listOf("GET /v1/profiles/ann_plays", "GET /v1/profiles/ann_plays/lists/$short"),
                requests.map { it.substringBefore('?') }.sorted(),
                "the address as opened is asked for, once",
            )
        }

    /** Opens the sample list at [address], whose answer is [list], and gives the link a visitor shares. */
    private suspend fun TestScope.sharedLink(
        address: String,
        list: String,
    ): String? {
        val app =
            app { request ->
                when (request.url.encodedPath) {
                    "/v1/profiles/ann_plays" -> json(OVERVIEW)
                    "/v1/profiles/ann_plays/lists/$address" -> json(list)
                    else -> json(NOT_FOUND, HttpStatusCode.NotFound)
                }
            }
        val screen = app.openUser("ann_plays", UserPart.Lists, address)
        advanceUntilIdle()
        return screen.state.get().shareUrl
    }

    @Test
    fun aListOpenedByItsWholeIdIsSharedByTheShortIdOfItsAnswer() =
        runFacadeTest {
            val short = LIST_ID.take(8)
            val named = LIST.replace("\"2026-12-02\"}", "\"2026-12-02\",\"short_id\":\"$short\"}")
            assertTrue(named != LIST, "the answer names the short ID")
            val link = sharedLink(LIST_ID, named)
            assertTrue(link?.endsWith("/u/Ann_Plays/lists/$short") == true, "got $link")
        }

    @Test
    fun aListOpenedByAShortIdThatItsAnswerDoesNotNameIsSharedWhole() =
        runFacadeTest {
            val link = sharedLink(LIST_ID.take(8), LIST)
            assertTrue(link?.endsWith("/u/Ann_Plays/lists/$LIST_ID") == true, "got $link")
        }

    @Test
    fun aMissingProfileHasNoNameAndNoTabs() =
        runFacadeTest {
            val screen = profileApp().openUser("nobody_here", UserPart.Overview, null)
            advanceUntilIdle()

            val view = screen.state.get()
            assertEquals(UserPhase.NotAvailable, view.phase)
            assertNull(view.name)
            assertNull(view.gamesCountText)
            assertEquals(emptyList(), view.lists.toList())
        }

    @Test
    fun anotherTabOfTheSameScreenKeepsTheProfileAndLinksToItself() =
        runFacadeTest {
            val screen = profileApp().openUser("ann_plays", UserPart.Overview, null)
            advanceUntilIdle()
            screen.show(UserPart.Games, back = false)

            assertEquals(UserPhase.Ready, screen.state.get().phase)
            advanceUntilIdle()

            val view = screen.state.get()
            assertEquals("Ann", view.name)
            assertEquals(2, view.results?.cards?.size)
            assertEquals(LoadStatus.Loading, view.wishlistResults?.phase, "a tab that was not shown is not read")
            assertTrue(view.shareUrl?.endsWith("/u/Ann_Plays/games") == true)
            assertEquals(1, requests.count { it == "GET /v1/profiles/ann_plays" })
        }

    @Test
    fun theGamesTabPagesAndKeepsItsSort() =
        runFacadeTest {
            val screen = profileApp().openUser("ann_plays", UserPart.Games, null)
            advanceUntilIdle()
            screen.setSort(LibrarySortKey.Name)
            advanceUntilIdle()
            screen.loadMore()
            advanceUntilIdle()

            val results = screen.state.get().results ?: error("no results")
            assertEquals(4, results.cards.size)
            assertEquals(MoreKind.Available, results.more)
            assertEquals("name", requests.last { "/games" in it }.substringAfter("sort=").substringBefore('&'))
        }
}
