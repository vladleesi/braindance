// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ListRequest
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.persistence.overwriteWithGarbage
import dev.vladleesi.braindanceapp.ui.library.LibraryListViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

// The test clock starts on December 11 at 14:40 UTC, and the pages show days in UTC.
private val Dec11 = LocalDate(2026, 12, 11)
private val Dec12 = LocalDate(2026, 12, 12)
private val Dec13 = LocalDate(2026, 12, 13)
private val Dec15 = LocalDate(2026, 12, 15)

/**
 * The date a page shows on the phone, over the real store, the sync engine and the fake server, through the view models
 * the screens use. A row shows its date only while the store has not changed it since the page was read, and a page
 * read after a change shows the new date. Every in-between state is looked at, since a screen can be drawn in any.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneAddedDatesTest {
    private fun datesTest(
        limits: RunLimits = RunLimits(),
        body: suspend TestScope.(Harness) -> Unit,
    ): TestResult =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = Harness(this, limits = limits)
            try {
                body(harness)
            } finally {
                harness.cleanUp()
                Dispatchers.resetMain()
            }
        }

    private fun Harness.library(section: LibrarySection = LibrarySection.All): LibraryViewModel {
        val library = LibraryViewModel(section, repository) { TimeZone.UTC }
        library.load()
        settle()
        return library
    }

    private fun Harness.listPage(listId: String): LibraryListViewModel {
        val list = LibraryListViewModel(listId, repository) { TimeZone.UTC }
        list.load()
        settle()
        return list
    }

    private fun LibraryViewModel.days(): List<LocalDate?> =
        state.value.pager
            ?.items
            .orEmpty()
            .map { it.addedOn }

    private fun LibraryListViewModel.days(): List<LocalDate?> =
        state.value.pager.items
            .map { it.addedOn }

    private fun Harness.today(): LocalDate = clock.now().toLocalDateTime(TimeZone.UTC).date

    private suspend fun Harness.storedDay(gameId: Long): LocalDate? =
        entry(gameId)?.addedAt?.let {
            Instant
                .fromEpochMilliseconds(it)
                .toLocalDateTime(TimeZone.UTC)
                .date
        }

    // Ph1 and Ph2: a chain of local changes that ends on the server's side keeps the server's date.

    @Test
    fun aGameSetToTheWishlistAndThenToAnotherStatusOfTheCollectionKeepsTheServersDateBeforeAndAfterTheSync() =
        datesTest { harness ->
            val added = harness.clock.now()
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.hours)
            harness.goOffline()

            harness.repository.setStatus(1, LibraryStatus.Wishlist)
            harness.settle()
            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()

            val offline =
                harness.repository
                    .page()
                    .value()
                    .items
                    .single()
                    .addedAt
            assertEquals(added, offline, "the server never dated it again, and offline the page says so")
            harness.goOnline()
            harness.repository.refreshNow()
            harness.settle()
            val synced =
                harness.repository
                    .page()
                    .value()
                    .items
                    .single()
                    .addedAt
            assertEquals(added, synced, "the server kept its date")
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aGameRemovedAndAddedBackWithAnotherStatusKeepsTheServersDateBeforeAndAfterTheSync() =
        datesTest { harness ->
            val added = harness.clock.now()
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.hours)
            harness.goOffline()

            harness.repository.removeFromCollection(1)
            harness.settle()
            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()

            val offline =
                harness.repository
                    .page()
                    .value()
                    .items
                    .single()
                    .addedAt
            assertEquals(added, offline, "the server holds the game and keeps its date")
            harness.goOnline()
            harness.repository.refreshNow()
            harness.settle()
            assertEquals(
                added,
                harness.repository
                    .page()
                    .value()
                    .items
                    .single()
                    .addedAt,
            )
        }

    // Ph3: a chain while a send is in flight.

    @Test
    fun aChainMadeWhileASendIsInFlightIsDatedNowAndTheAnswerThenSettlesIt() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(1.days)
            val held = harness.hold("POST sync", 1)

            harness.repository.setStatus(1, LibraryStatus.Wishlist)
            harness.pass(8.seconds)
            assertEquals(1, harness.backend.count("POST sync"), "the first change is in flight")
            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()

            assertEquals(harness.today(), harness.storedDay(1), "the server may have crossed, so by the crossing")
            held.complete(Unit)
            harness.pass(LONG_WAIT / 20)
            assertEquals(0, harness.pendingRows().size)
            assertEquals(harness.entry(1)?.serverAddedAt, harness.entry(1)?.addedAt, "the answers settled the date")
        }

    // Ph4: the page read before a local move, and the page read after.

    @Test
    fun aPageReadBeforeALocalCrossingHasNoDateAndAPageReadAfterItHasTheLocalDate() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            val before = harness.library()
            assertEquals(listOf(Dec11), before.days())
            harness.pass(1.days)
            harness.repository.readGame(1)
            harness.goOffline()

            harness.repository.setStatus(1, LibraryStatus.Wishlist)
            harness.settle()

            assertEquals(
                emptyList<LocalDate?>(),
                before.days(),
                "the page read before the crossing: the row left All games",
            )
            assertEquals(listOf(Dec12), harness.library(LibrarySection.Wishlist).days(), "the page read after it")
        }

    @Test
    fun aChangeInsideTheShelfKeepsTheDateOfAPageReadBeforeIt() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            val before = harness.library()
            harness.pass(1.days)
            harness.repository.readGame(1)
            harness.goOffline()

            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()
            assertEquals(listOf(Dec11), before.days())
            assertEquals(listOf(Dec11), harness.library().days())
        }

    @Test
    fun aTapThatCrossesSidesMovesTheKeyBeforeTheStoreHasStoredAnything() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.backend.serverSetStatus(2, "playing")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.repository.readGame(2)
            harness.goOffline()
            val page =
                harness.repository
                    .page()
                    .value()
                    .items
                    .associateBy { it.gameId }
            val dates = { harness.repository.memory.value.datesCurrentFrom }

            harness.repository.setStatus(1, LibraryStatus.Wishlist)
            harness.repository.setStatus(2, LibraryStatus.Completed)

            // No settle yet: the actor has not run, so only the tap itself can have moved a key.
            assertTrue(dates().entry(1) > page.getValue(1).readSequence, "a crossing")
            assertTrue(dates().entry(2) <= page.getValue(2).readSequence, "a change inside the shelf moves nothing")
        }

    @Test
    fun aTapOnAListMovesThatListsKeyAtOnceAndDeletingAListMovesTheKeyOfEveryGameOnItThatIsKnown() =
        datesTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Co-op")
            harness.backend.serverAddToList(LIST_A, 1)
            harness.backend.serverAddToList(LIST_A, 2)
            harness.backend.serverSetStatus(3, "playing")
            harness.signInAndSync()
            listOf(1L, 2L, 3L).forEach { harness.repository.readGame(it) }
            harness.goOffline()
            val dates = { harness.repository.memory.value.datesCurrentFrom }
            val before = dates()

            harness.repository.setOnList(LIST_A, 3, true)
            assertTrue(dates().listItem(LIST_A, 3) > before.listItem(LIST_A, 3), "a game put on the list")
            assertEquals(before.listItem(LIST_A, 1), dates().listItem(LIST_A, 1), "and no other")
            harness.repository.deleteList(LIST_A)

            assertTrue(dates().listItem(LIST_A, 1) > before.listItem(LIST_A, 1), "a game the list holds")
            assertTrue(dates().listItem(LIST_A, 3) > before.listItem(LIST_A, 3), "and another")
            assertEquals(before.entry(1), dates().entry(1), "no shelf date moves")
        }

    // Ph5 and Ph6: a rejected move, and another device's move through the sync.

    @Test
    fun aMoveTheServerRejectsHidesThePageReadAfterTheMoveAndTheNextReadHasTheServersDate() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "wishlist")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(1.days)
            harness.goOffline()
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.settle()
            val afterTheMove = harness.library(LibrarySection.All)
            assertEquals(listOf(Dec12), afterTheMove.days(), "read after the local crossing, before the rejection")

            harness.backend.outcome = { "rejected" to "library_full" }
            harness.goOnline()
            harness.repository.refreshNow()
            harness.settle()

            assertEquals(
                emptyList<LocalDate?>(),
                afterTheMove.days(),
                "the revert put the game back on the wishlist, so the row and its date left All games",
            )
            assertEquals(listOf(Dec11), harness.library(LibrarySection.Wishlist).days(), "the next read")
        }

    @Test
    fun aGameAnotherDeviceMovedAcrossLosesItsDateOnThePagesReadBeforeAndShowsItOnTheNextRead() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            val before = harness.library()
            harness.pass(1.days)

            harness.backend.serverSetStatus(1, "wishlist")
            harness.repository.refreshNow()
            harness.settle()

            assertEquals(listOf(null), before.days())
            assertEquals(listOf(Dec12), harness.library(LibrarySection.Wishlist).days())
        }

    // R3: another device moves a game across and back.

    @Test
    fun aGameAnotherDeviceMovedAcrossAndBackKeepsItsShelfButLosesTheDateOfPagesReadBefore() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            val before = harness.library()
            assertEquals(listOf(Dec11), before.days())
            harness.pass(1.days)

            harness.backend.serverSetStatus(1, "wishlist")
            harness.pass(1.hours)
            harness.backend.serverSetStatus(1, "playing")
            harness.repository.refreshNow()
            harness.settle()

            assertEquals(listOf(null), before.days(), "the server dated the game again, on the same side")
            assertEquals(listOf(Dec12), harness.library().days(), "the next read has the new date")
        }

    // R1: the answer to an earlier send is deferred.

    @Test
    fun aChainMadeWhileASendWaitsForADeferredAnswerEndsWithTheServersDateAndHidesThePageOfTheMeanwhile() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.days)
            val held = harness.hold("POST sync", 1)
            harness.backend.outcome = { "deferred" to null }

            harness.repository.setStatus(1, LibraryStatus.Wishlist)
            harness.pass(8.seconds)
            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()
            val meanwhile = harness.library()
            assertEquals(listOf(Dec13), meanwhile.days(), "dated now: the earlier send may have crossed on the server")

            held.complete(Unit)
            harness.pass(1.seconds)
            assertEquals(1, harness.backend.received.size, "the first request reached the server")
            assertEquals(1, harness.pendingRows().size, "the answer was deferred, so the change waits")
            assertEquals(Dec13, harness.storedDay(1), "and nothing has replaced the date yet")
            harness.backend.outcome = { null }
            harness.pass(LONG_WAIT / 20)

            assertEquals(0, harness.pendingRows().size)
            assertEquals(Dec11, harness.storedDay(1), "the server did not date it again")
            assertEquals(listOf(null), meanwhile.days(), "the date the page showed was never the server's")
            assertEquals(listOf(Dec11), harness.library().days(), "a new read has the server's date")
        }

    // R2: an unsent chain that crosses sides, ended by a change inside the new side on a later day.

    @Test
    fun anUnsentChainThatCrossedAndEndsInsideTheNewSideIsDatedByTheServerAtTheSyncAndHidesThePageOfTheMeanwhile() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "wishlist")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.days)
            harness.goOffline()
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.settle()
            harness.pass(1.days)
            val meanwhile = harness.library()
            assertEquals(listOf(Dec13), meanwhile.days(), "dated by the crossing")
            harness.pass(1.days)
            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()
            assertEquals(listOf(Dec13), meanwhile.days(), "a change inside the shelf keeps the date")

            harness.goOnline()
            harness.repository.refreshNow()
            harness.settle()

            assertEquals(Dec15, harness.storedDay(1), "the server dates the crossing at the last change")
            assertEquals(listOf(null), meanwhile.days(), "so the page read in between is out of date")
            assertEquals(listOf(Dec15), harness.library().days())
        }

    // No change.

    @Test
    fun aFullResyncAgainstAnIdenticalServerAndASameSideChangeThatIsSentKeepEveryDate() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.backend.serverSetStatus(2, "wishlist")
            harness.signInAndSync()
            val shelf = harness.library()
            val wishlist = harness.library(LibrarySection.Wishlist)
            harness.repository.readGame(1)
            harness.pass(8.days)

            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()
            harness.repository.refreshNow()
            harness.settle()

            assertEquals(listOf(Dec11), shelf.days(), "a change inside the shelf, sent and answered")
            assertEquals(listOf(Dec11), wishlist.days(), "a week later a full resync read every row again")
            assertTrue(harness.syncState().firstSyncDone)
        }

    @Test
    fun theFirstSyncAndAFullResyncReportNoDateAndMoveNoKey() =
        datesTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Co-op")
            harness.backend.serverAddToList(LIST_A, 1)
            harness.backend.serverSetStatus(1, "playing")
            harness.backend.serverSetStatus(2, "wishlist")
            harness.signInAndSync()
            val afterFirst = harness.repository.memory.value.datesCurrentFrom
            assertEquals(emptyMap(), afterFirst.entries)
            assertEquals(emptyMap(), afterFirst.listItems)

            harness.pass(8.days)
            harness.repository.refreshNow()
            harness.settle()

            val afterResync = harness.repository.memory.value.datesCurrentFrom
            assertEquals(emptyMap(), afterResync.entries, "a resync that finds the same dates moves nothing")
            assertEquals(emptyMap(), afterResync.listItems)
        }

    // Ph7: a list delete the server rejects.

    @Test
    fun aListDeleteTheServerRejectsPutsItsGamesBackWithTheServersDates() =
        datesTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Co-op")
            harness.backend.serverAddToList(LIST_A, 1)
            harness.signInAndSync()
            harness.repository.readGame(1)
            val before = harness.listPage(LIST_A)
            assertEquals(listOf(Dec11), before.days())
            val servers = checkNotNull(harness.item(LIST_A, 1)).serverAddedAt
            harness.pass(2.days)
            harness.goOffline()

            // The removal is sent and its answer lost, so the put back after it is a change of its own, dated now.
            harness.repository.setOnList(LIST_A, 1, false)
            harness.pass(8.seconds)
            harness.repository.setOnList(LIST_A, 1, true)
            harness.settle()
            assertEquals(harness.clock.now().toEpochMilliseconds(), harness.item(LIST_A, 1)?.addedAt)
            harness.repository.deleteList(LIST_A)
            harness.settle()

            harness.backend.outcome = { change -> ("rejected" to "invalid_name").takeIf { change.kind == KIND_LIST } }
            harness.goOnline()
            harness.repository.refreshNow()
            harness.settle()

            val row = checkNotNull(harness.item(LIST_A, 1))
            assertEquals(true, row.present, "the list is back with its game")
            assertEquals(servers, row.addedAt, "and the game has the date the server holds")
            assertEquals(listOf(null), before.days(), "a page read before the delete")
            assertEquals(listOf(Dec11), harness.listPage(LIST_A).days(), "a page read after it")
        }

    // Reads that follow a write, and the cancelled run.

    @Test
    fun aReadQueuedRightAfterALocalCrossingShowsTheNewDate() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.pass(1.days)
            harness.repository.readGame(1)
            harness.goOffline()

            harness.repository.setStatus(1, LibraryStatus.Wishlist)
            val wishlist = harness.library(LibrarySection.Wishlist)

            assertEquals(listOf(Dec12), wishlist.days(), "the read waited for the write and was stamped after it")
        }

    @Test
    fun aRunCancelledRightAfterAPageThatMovedADateStillHidesThePageReadBefore() =
        datesTest { harness ->
            // The device holds game 3 as a row the server does not know and the feed will never mention again.
            harness.signInAndSync()
            harness.repository.readGame(99)
            harness.inspect { database, _, _ ->
                val added = harness.clock.now().toEpochMilliseconds()
                database.entries().upsert(
                    EntryRow(3, SHELF_COLLECTION, "playing", null, added, null, null, null, null, 1),
                )
            }
            val before = harness.library()
            assertEquals(listOf(Dec11), before.days())
            // A week on, the run starts with a full resync, whose sweep deletes game 3, which the server never had.
            harness.pass(8.days)
            harness.backend.gate = { route, _ -> if (route == "GET overview") delay(4.seconds) }

            val refresh = async { harness.repository.refreshNow() }
            harness.pass(1.seconds)
            harness.repository.setStatus(99, LibraryStatus.Playing)
            harness.settle()
            val flushed = harness.repository.flush(10.seconds)
            harness.backend.gate = { _, _ -> }
            harness.pass(LONG_WAIT / 20)
            refresh.await()

            assertEquals(FlushResult.Saved, flushed)
            val sweptByTheCancelledRun = harness.reports.none { (_, report) -> 3L in report.changedDates.entries }
            assertTrue(sweptByTheCancelledRun, "the sweep was in the run the flush cancelled, which never reported")
            assertEquals(listOf(null), before.days(), "the cancelled run's sweep deleted the row the page showed")
        }

    // The floor.

    @Test
    fun everyStepThatReplacesTheDatabaseMovesTheFloorUpAndAReadAfterTheAdoptionIsCurrent() =
        datesTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signIn()
            val afterSessionEnd = harness.repository.memory.value.datesCurrentFrom
            harness.settle()
            harness.pass(PAST_DEBOUNCE)

            val adopted = harness.repository.memory.value.datesCurrentFrom
            assertEquals(adopted.sequence, adopted.floor)
            assertEquals(afterSessionEnd.sequence + 2, adopted.sequence, "the wipe, then the adoption")
            assertEquals(listOf(Dec11), harness.library().days(), "a page read after it is current")
        }

    @Test
    fun aDamagedDatabaseThatIsDeletedAndMadeAgainMovesTheFloorUp() =
        datesTest { harness ->
            harness.signInAndSync()
            harness.stop()
            overwriteWithGarbage(harness.files.path)
            harness.start()
            harness.settle()
            harness.pass(PAST_DEBOUNCE)

            val dates = harness.repository.memory.value.datesCurrentFrom
            assertEquals(1L, dates.sequence, "adopting is the only step this repository took")
            assertEquals(1L, dates.floor)
        }

    // The repository stamps the games a deleted list held, also those it does not know.

    @Test
    fun deletingAListStampsEveryGameItHeldAlsoThoseThisProcessNeverRead() =
        datesTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Co-op")
            harness.backend.serverAddToList(LIST_A, 1)
            harness.backend.serverAddToList(LIST_A, 2)
            harness.signInAndSync()
            harness.repository.readGame(1)
            val read = harness.repository.listGames(ListRequest(LIST_A, LibrarySort.Added, null, null)).value()
            val readSequence =
                read.page.items
                    .first()
                    .readSequence
            val dates = { harness.repository.memory.value.datesCurrentFrom }
            assertTrue(dates().listItem(LIST_A, 2) <= readSequence, "a page read after the sync is current")

            harness.repository.deleteList(LIST_A)
            harness.settle()

            assertTrue(dates().listItem(LIST_A, 1) > readSequence, "a game this process knows")
            assertTrue(dates().listItem(LIST_A, 2) > readSequence, "and one it never read, which only the store knew")
        }
}
