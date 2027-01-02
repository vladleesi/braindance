// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameRelease
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ListRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds

class ShelfQueryTest {
    @Test
    fun keysetPagesNeitherSkipNorRepeatWhenAGameLeavesTheShelfBetweenLoads() =
        harnessTest { harness ->
            (1L..100L).forEach {
                harness.backend.serverSetStatus(it, "playing")
                harness.pass(1.milliseconds)
            }
            harness.signInAndSync()

            val first = harness.repository.page().value()
            assertEquals((100L downTo 53L).toList(), first.items.map { it.gameId })
            assertEquals(100, first.total)
            harness.repository.readGame(100)
            harness.repository.removeFromCollection(100)
            harness.settle()
            val second = harness.repository.page(cursor = first.nextCursor).value()
            val third = harness.repository.page(cursor = second.nextCursor).value()

            assertEquals((52L downTo 5L).toList(), second.items.map { it.gameId }, "no game skipped after the removal")
            assertEquals((4L downTo 1L).toList(), third.items.map { it.gameId })
            assertEquals(99, third.total)
            assertNull(third.nextCursor)
        }

    @Test
    fun aFirstPageReadAgainBringsTheShownGamesUpToAHundred() =
        harnessTest { harness ->
            (1L..130L).forEach {
                harness.backend.serverSetStatus(it, "playing")
                harness.pass(1.milliseconds)
            }
            harness.signInAndSync()

            val again = harness.repository.page(shown = 96).value()
            val rest = harness.repository.page(cursor = again.nextCursor).value()
            val most = harness.repository.page(shown = 144).value()

            assertEquals((130L downTo 35L).toList(), again.items.map { it.gameId })
            assertEquals((34L downTo 1L).toList(), rest.items.map { it.gameId })
            assertEquals(100, most.items.size)
        }

    @Test
    fun nameSortIgnoresCaseAndPutsAnUnavailableGameLast() =
        harnessTest { harness ->
            listOf(1L to "Zelda", 2L to "alpha", 3L to "Émile", 4L to "éclair", 5L to "Beta").forEach { (id, name) ->
                harness.backend.game(id, name)
                harness.backend.serverSetStatus(id, "playing")
            }
            harness.backend.serverSetStatus(6, "playing")
            harness.backend.serverForgetGame(6)
            harness.signInAndSync()

            val names =
                harness.repository
                    .page(sort = LibrarySort.Name)
                    .value()
                    .items
                    .map { it.facts?.name }

            assertEquals(listOf("alpha", "Beta", "Zelda", "éclair", "Émile", null), names)
        }

    @Test
    fun releaseSortUsesTheEndOfThePeriodAndPutsToBeAnnouncedLast() =
        harnessTest { harness ->
            listOf(
                Triple(1L, "2026-03-15", "day"),
                Triple(2L, "2026-03-01", "month"),
                Triple(3L, "2026-01-01", "quarter"),
                Triple(4L, "2026-01-01", "year"),
            ).forEach { (id, date, precision) ->
                harness.backend.game(id, "Game $id", release = GameRelease(date, precision))
                harness.backend.serverSetStatus(id, "playing")
            }
            harness.backend.game(5, "TBA game")
            harness.backend.serverSetStatus(5, "playing")
            harness.backend.serverSetStatus(6, "playing")
            harness.backend.serverForgetGame(6)
            harness.signInAndSync()

            val ids =
                harness.repository
                    .page(sort = LibrarySort.Release)
                    .value()
                    .items
                    .map { it.gameId }

            assertEquals(
                listOf(1L, 2L, 3L, 4L, 5L, 6L),
                ids,
                "day, then the month and quarter ending 31 March, then the year",
            )
        }

    @Test
    fun searchMatchesAnAccentedCapitalWhenTheTypedLetterIsCapital() =
        harnessTest { harness ->
            listOf(
                1L to "Émile",
                2L to "éclair",
                3L to "Plain",
                4L to "100% Orange",
                5L to "a_b",
                6L to "axb",
                7L to "1000 Days",
                8L to "a\\b",
            ).forEach { (id, name) ->
                harness.backend.game(id, name)
                harness.backend.serverSetStatus(id, "playing")
            }
            harness.signInAndSync()

            assertEquals(
                setOf(1L, 2L),
                harness.repository
                    .page(query = "É")
                    .value()
                    .items
                    .map { it.gameId }
                    .toSet(),
            )
            assertEquals(
                listOf(4L),
                harness.repository
                    .page(query = "100%")
                    .value()
                    .items
                    .map { it.gameId },
                "a percent sign is not a wildcard: 1000 Days does not match 100%",
            )
            assertEquals(
                listOf(5L),
                harness.repository
                    .page(query = "a_b")
                    .value()
                    .items
                    .map { it.gameId },
                "a_b, not axb",
            )
            assertEquals(
                listOf(8L),
                harness.repository
                    .page(query = "a\\b")
                    .value()
                    .items
                    .map { it.gameId },
                "a backslash is matched as it was typed",
            )
            assertEquals(
                listOf(5L),
                harness.repository.page(query = "_").value().items.map {
                    it.gameId
                },
                "an underscore is not a wildcard",
            )
            assertEquals(
                0,
                harness.repository
                    .page(query = "zzz")
                    .value()
                    .total,
            )
        }

    @Test
    fun statusAndWishlistShelvesAreSeparate() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.backend.serverSetStatus(2, "completed")
            harness.backend.serverSetStatus(3, "wishlist")
            harness.signInAndSync()

            assertEquals(
                listOf(2L, 1L),
                harness.repository
                    .page()
                    .value()
                    .items
                    .map { it.gameId },
            )
            assertEquals(
                listOf(1L),
                harness.repository
                    .page(status = LibraryStatus.Playing)
                    .value()
                    .items
                    .map { it.gameId },
            )
            assertEquals(
                listOf(3L),
                harness.repository
                    .page(wishlist = true)
                    .value()
                    .items
                    .map { it.gameId },
            )
            assertEquals(
                GameStanding.OnWishlist,
                harness.repository
                    .page(wishlist = true)
                    .value()
                    .items
                    .single()
                    .standing,
            )
        }

    @Test
    fun aListPageIsInTheOrderGamesWereAddedAndShowsStandings() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.backend.serverSetStatus(1, "playing")
            listOf(3L, 1L, 2L).forEach {
                harness.backend.serverAddToList(LIST_A, it)
                harness.pass(5.milliseconds)
            }
            harness.signInAndSync()

            val result = harness.repository.listGames(ListRequest(LIST_A, LibrarySort.Added, null, null)).value()

            assertEquals(listOf(3L, 1L, 2L), result.page.items.map { it.gameId })
            assertEquals("Mine", result.header?.name)
            assertEquals(3, result.header?.gameCount)
            assertEquals(GameStanding.InCollection(LibraryStatus.Playing), result.page.items[1].standing)
            assertEquals(GameStanding.NotInLibrary, result.page.items[0].standing)
        }

    @Test
    fun aMissingListIsNotFound() =
        harnessTest { harness ->
            harness.signInAndSync()

            val read = harness.repository.listGames(ListRequest(LIST_B, LibrarySort.Added, null, null))

            assertEquals(LibraryRead.Failed(LibraryReadFailure.NotFound), read)
        }

    @Test
    fun aListShowsTheFirstFourCoversOfItsGamesThatHaveOneInTheOrderTheyWereAdded() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Mine")
            (1L..6L).forEach {
                // Game 3 is an adult game, which has no cover.
                harness.backend.game(it, adult = it == 3L)
                harness.backend.serverAddToList(LIST_A, it)
                harness.pass(5.milliseconds)
            }
            harness.signInAndSync()

            val list =
                harness.repository.memory.value.summary
                    ?.lists
                    ?.single()

            assertEquals(
                listOf("1", "2", "4", "5"),
                list?.coverUrls?.map { it.substringAfterLast("/co").substringBefore('.') },
                "four covers, skipping the game without one, and not the sixth game's",
            )
        }

    @Test
    fun aListWithADeleteWaitingIsNotFoundWhileItsGamesAreHidden() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.backend.serverAddToList(LIST_A, 1)
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.deleteList(LIST_A)
            harness.settle()

            val read = harness.repository.listGames(ListRequest(LIST_A, LibrarySort.Added, null, null))

            assertEquals(LibraryRead.Failed(LibraryReadFailure.NotFound), read)
        }
}
