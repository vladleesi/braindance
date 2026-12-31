// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.ui.common.PagerMore
import dev.vladleesi.braindanceapp.ui.common.PagerPhase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds

/** Search, sort, and paging of a shelf, on virtual time. */
class LibraryPagerTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = CoroutineScope(dispatcher + Job())
    private val calls = mutableListOf<Triple<LibrarySort, String?, String?>>()
    private val gates = mutableMapOf<String?, CompletableDeferred<Unit>>()

    /** How many shown games each read asked to have again. */
    private val asked = mutableListOf<Int>()
    private val pager =
        LibraryPager<Int>(scope, LibrarySort.Added, { it }) { sort, query, cursor, shown ->
            calls += Triple(sort, query, cursor)
            asked += shown
            gates[query]?.await()
            LibraryRead.Value(
                LibraryPage(
                    listOf((query?.length ?: 0) * 100 + (cursor?.toInt() ?: 0) + 1),
                    total = 10,
                    nextCursor =
                        if (cursor == null) {
                            "1"
                        } else {
                            null
                        },
                ),
            )
        }

    private fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                block()
            } finally {
                scope.coroutineContext[Job]?.cancel()
            }
        }

    @Test
    fun onlyAReadOfTheFirstPageBehindTheSameGamesAsksForThemAll() =
        test {
            pager.start()
            advanceUntilIdle()
            pager.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(0, 0), asked, "the first page and the next one")
            asked.clear()

            pager.reload()
            advanceUntilIdle()
            pager.setSort(LibrarySort.Name)
            advanceUntilIdle()
            pager.setSearch("zelda")
            advanceUntilIdle()
            pager.start()
            advanceUntilIdle()

            assertEquals(listOf(2, 0, 0, 1), asked, "a reload, a new sort, a new search, and the same again")
        }

    @Test
    fun aSearchWaitsThreeHundredMillisecondsAndOnlyTheLastTextIsSent() =
        test {
            pager.start()
            advanceUntilIdle()
            calls.clear()
            pager.setSearch("z")
            advanceTimeBy(200.milliseconds)
            pager.setSearch("ze")
            advanceTimeBy(299.milliseconds)
            runCurrent()
            assertEquals(0, calls.size, "nothing yet")
            advanceTimeBy(1.milliseconds)
            runCurrent()
            assertEquals(1, calls.size)
            assertEquals("ze", calls.single().second)
            assertNull(calls.single().third)
            assertEquals("ze", pager.state.value.query)
        }

    @Test
    fun aSearchIsTrimmedAndTextThatCleansToNothingClearsTheSearch() =
        test {
            pager.start()
            advanceUntilIdle()
            pager.setSearch("  zelda  ")
            advanceUntilIdle()
            assertEquals("zelda", pager.state.value.query)
            pager.setSearch("   ")
            advanceUntilIdle()
            assertNull(pager.state.value.query)
            pager.setSearch("a".repeat(101))
            advanceUntilIdle()
            assertNull(pager.state.value.query, "over 100 characters is not sent")
        }

    @Test
    fun anAnswerThatIsNoLongerTheNewestIsIgnored() =
        test {
            gates["old"] = CompletableDeferred()
            pager.start()
            advanceUntilIdle()
            pager.setSearch("old")
            advanceTimeBy(300.milliseconds)
            runCurrent()
            pager.setSearch("new")
            advanceUntilIdle()
            gates.getValue("old").complete(Unit)
            advanceUntilIdle()
            assertEquals("new", pager.state.value.query)
            assertEquals(listOf(301), pager.state.value.items, "only the newest search's page is shown")
        }

    @Test
    fun aNewSortKeepsTheCardsOnScreenUntilTheNewPageArrives() =
        test {
            pager.start()
            advanceUntilIdle()
            val before = pager.state.value.items
            gates[null] = CompletableDeferred()
            pager.setSort(LibrarySort.Name)
            runCurrent()
            assertEquals(before, pager.state.value.items)
            assertEquals(true, pager.state.value.reloading)
            gates.getValue(null).complete(Unit)
            advanceUntilIdle()
            assertEquals(false, pager.state.value.reloading)
        }

    @Test
    fun aFailedFirstLoadOffersRetryAndAFailedReloadKeepsThePage() =
        test {
            var fail = true
            val own =
                LibraryPager<Int>(scope, LibrarySort.Added, { it }) { _, _, _, _ ->
                    if (fail) {
                        LibraryRead.Failed(LibraryReadFailure.Network)
                    } else {
                        LibraryRead.Value(LibraryPage(listOf(1), 1, null))
                    }
                }
            own.start()
            advanceUntilIdle()
            assertIs<PagerPhase.Failed>(own.state.value.phase)
            fail = false
            own.retry()
            advanceUntilIdle()
            assertEquals(listOf(1), own.state.value.items)
            fail = true
            own.reload()
            advanceUntilIdle()
            assertEquals(listOf(1), own.state.value.items)
            assertEquals(true, own.state.value.reloadFailed)
        }

    @Test
    fun loadMoreAddsTheNextPageAndDoesNotRepeatAGame() =
        test {
            pager.start()
            advanceUntilIdle()
            pager.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(1, 2), pager.state.value.items)
            assertEquals(PagerMore.None, pager.state.value.more)
        }

    @Test
    fun loadMoreWhileANewSortLoadsDoesNotMixCursorsOrStrandTheReload() =
        test {
            pager.start()
            advanceUntilIdle()
            gates[null] = CompletableDeferred()
            pager.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(PagerMore.Available, pager.state.value.more, "the button still shows while the cards stay")
            pager.loadMore()
            advanceUntilIdle()
            gates.getValue(null).complete(Unit)
            advanceUntilIdle()
            assertEquals(
                listOf<Triple<LibrarySort, String?, String?>>(
                    Triple(LibrarySort.Added, null, null),
                    Triple(LibrarySort.Name, null, null),
                ),
                calls,
                "no next page was asked with the old sort's cursor",
            )
            assertEquals(false, pager.state.value.reloading, "the progress bar does not stay for good")
            assertEquals(LibrarySort.Name, pager.state.value.sort)
            assertEquals(listOf(1), pager.state.value.items)
        }

    @Test
    fun aNextPageThatWasRunningWhenTheFirstPageReloadsIsOfferedAgain() =
        test {
            pager.start()
            advanceUntilIdle()
            gates[null] = CompletableDeferred()
            pager.loadMore()
            runCurrent()
            assertEquals(PagerMore.Loading, pager.state.value.more)
            pager.reload()
            runCurrent()
            assertEquals(PagerMore.Available, pager.state.value.more, "the cancelled next page is not stuck loading")
        }
}
