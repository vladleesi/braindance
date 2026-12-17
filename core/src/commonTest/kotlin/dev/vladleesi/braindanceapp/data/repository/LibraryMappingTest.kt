// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import dev.vladleesi.braindanceapp.data.library.GameRelease
import dev.vladleesi.braindanceapp.data.library.LibraryGame
import dev.vladleesi.braindanceapp.data.library.LibraryLimits
import dev.vladleesi.braindanceapp.data.library.LibraryList
import dev.vladleesi.braindanceapp.data.library.LibraryOverview
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ListGame
import dev.vladleesi.braindanceapp.data.library.ListGamesPage
import dev.vladleesi.braindanceapp.data.library.OverviewList
import dev.vladleesi.braindanceapp.data.library.ShelfItem
import dev.vladleesi.braindanceapp.data.library.ShelfPage
import dev.vladleesi.braindanceapp.data.library.StatusCounts
import dev.vladleesi.braindanceapp.data.models.games.Cover
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Wire models become domain types, and what breaks the contract is an error, never a placeholder. */
class LibraryMappingTest {
    private fun list(
        name: String?,
        deleted: Boolean,
    ) = LibraryList("id", name, null, 0, deleted, 1, "2026-12-01T00:00:00Z", "2026-12-01T00:00:00Z")

    @Test
    fun aLiveListWithoutANameBreaksTheContract() {
        assertFailsWith<LibraryContractException> { list(name = null, deleted = false).toHeader() }
        assertEquals("Co-op", list(name = "Co-op", deleted = false).toHeader()?.name)
    }

    @Test
    fun aTombstoneIsNotAListAndAListReadWithOneMeansTheListIsGone() {
        assertNull(list(name = null, deleted = true).toHeader())
        val page = ListGamesPage(list = list(null, deleted = true), items = emptyList(), total = 0)
        assertFailsWith<ListGoneException> { page.toResult() }
    }

    @Test
    fun coversAsTheBackendSendsThemBecomeHttpsWebpAddressesAtTheCardSize() {
        // The backend sends IGDB's protocol-relative thumbnail address, as it does for every game list.
        val sent = Cover(id = null, url = "//images.igdb.com/igdb/image/upload/t_thumb/co1abc.jpg")
        val expected = "https://images.igdb.com/igdb/image/upload/t_720p/co1abc.webp"
        val shelf =
            ShelfPage(
                items =
                    listOf(
                        ShelfItem(1, "playing", "2026-12-01T00:00:00Z", 1, LibraryGame(1, "G", sent, null, false)),
                    ),
                total = 1,
            ).toPage()
        assertEquals(
            expected,
            shelf.items
                .single()
                .facts
                ?.coverUrl,
        )

        val overview =
            LibraryOverview(
                collection = StatusCounts(0, 0, 0, 0, 0, 0),
                wishlist = 0,
                lists =
                    listOf(
                        OverviewList(
                            "id",
                            "Co-op",
                            null,
                            1,
                            false,
                            1,
                            "2026-12-01T00:00:00Z",
                            "2026-12-01T00:00:00Z",
                            listOf(sent),
                        ),
                    ),
                limits = LibraryLimits(1, 1, 1, 1),
            )
        assertEquals(
            listOf(expected),
            overview
                .toSummary()
                .lists
                .single()
                .coverUrls,
        )
    }

    @Test
    fun releaseDatesKeepTheirPrecisionAndAnUnknownPrecisionIsNoDate() {
        fun facts(
            date: String,
            precision: String,
        ) = ShelfPage(
            items =
                listOf(
                    ShelfItem(
                        1,
                        "playing",
                        "2026-12-01T00:00:00Z",
                        1,
                        LibraryGame(1, "G", null, GameRelease(date, precision), false),
                    ),
                ),
            total = 1,
        ).toPage().items.single().facts?.release
        assertEquals(ReleaseDate(LocalDate(2026, 10, 29), ReleasePrecision.Day), facts("2026-10-29", "day"))
        assertEquals(ReleasePrecision.Quarter, facts("2026-10-01", "quarter")?.precision)
        assertNull(facts("2026-10-01", "decade"))
        assertFailsWith<LibraryContractException> { facts("not a date", "day") }
    }

    @Test
    fun statusesAndTheListsStandingMapToStandings() {
        assertEquals(GameStanding.NotInLibrary, GameStanding.ofApiName(null))
        assertEquals(GameStanding.OnWishlist, GameStanding.ofApiName("wishlist"))
        assertEquals(GameStanding.InCollection(LibraryStatus.Paused), GameStanding.ofApiName("paused"))
        assertEquals(GameStanding.InCollection(null), GameStanding.ofApiName("from-a-newer-api"))
        val entry =
            ListGamesPage(
                list = null,
                items = listOf(ListGame(5, "2026-12-01T00:00:00Z", "wishlist", null)),
                total = 1,
            ).toResult().page.items.single()
        assertEquals(GameStanding.OnWishlist, entry.standing)
        assertNull(entry.facts, "a game IGDB no longer knows has no facts")
    }
}
