// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.SyncChange
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class PushOutcomeTest {
    /** Signs in, lets the first sync end, makes [change] while offline, and goes back online with [rule] in force. */
    private suspend fun Harness.pushing(
        rule: (SyncChange) -> Pair<String, String?>?,
        change: suspend () -> Unit,
    ) {
        signInAndSync()
        goOffline()
        change()
        pass(5.seconds)
        backend.outcome = rule
        goOnline()
        pass(LONG_WAIT / 20)
    }

    private fun Harness.failure() = (repository.notice.value?.content as? LibraryNoticeContent.Failed)?.failure

    @Test
    fun anAppliedChangeBecomesTheServersState() =
        harnessTest { harness ->
            harness.pushing({ null }) {
                harness.repository.readGame(5)
                harness.repository.setStatus(5, LibraryStatus.Playing)
            }

            assertNull(harness.pendingEntry(5))
            assertEquals("playing", harness.entry(5)?.serverStatus)
            assertEquals("playing", harness.entry(5)?.status)
            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
        }

    @Test
    fun aChangeMadeWhileItsRequestWasInFlightKeepsTheNewerIntent() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            val held = CompletableDeferred<Unit>()
            harness.backend.gate = { route, index -> if (route == "POST sync" && index == 1) held.await() }
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(10.seconds)
            assertEquals(1, harness.backend.count("POST sync"), "the first request is in flight")

            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.settle()
            held.complete(Unit)
            harness.pass(LONG_WAIT / 20)

            assertEquals(2, harness.backend.count("POST sync"), "the newer intent went in a second request")
            assertEquals(mapOf(5L to "completed"), harness.backend.liveEntries())
            assertNull(harness.pendingEntry(5))
            assertEquals("completed", harness.entry(5)?.status)
        }

    @Test
    fun anIgnoredChangeShowsTheServersNewerState() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(5.seconds)
            // Another device set the status after this change was made.
            harness.backend.serverSetStatus(
                5,
                "dropped",
                statusTime =
                    harness.clock.now().toEpochMilliseconds() + 60_000,
            )
            harness.goOnline()
            harness.pass(LONG_WAIT / 20)

            assertNull(harness.pendingEntry(5))
            assertEquals("dropped", harness.entry(5)?.status)
            assertEquals(null, harness.failure(), "an ignored change needs no notice")
        }

    /**
     * The real server answers `ignored` without the entry for a change that sets a status when the change said `known`
     * and a deletion it no longer keeps beats it (decision S3, ES I0, C5-12). The game is absent on the server, so the
     * change ends and so does the game on the device, with no notice. Before, such an answer was taken for a contract
     * break and the change was retried for ever.
     */
    @Test
    fun anIgnoredAnswerWithoutStateForAStatusChangeEndsItAndTheGameIsAbsent() =
        harnessTest { harness ->
            harness.pushing({ "ignored" to null }) {
                harness.repository.readGame(5)
                harness.repository.setStatus(5, LibraryStatus.Playing)
            }

            assertNull(harness.pendingEntry(5), "the change ended")
            assertNull(harness.entry(5), "the game is absent on both sides")
            assertEquals(null, harness.failure())
            assertEquals(0, harness.reports.sumOf { it.second.unmatched }, "the answer said enough")
        }

    @Test
    fun aDeferredChangeStaysQueuedWithBackoffAndNoNotice() =
        harnessTest { harness ->
            harness.pushing({ "deferred" to null }) {
                harness.repository.readGame(5)
                harness.repository.setStatus(5, LibraryStatus.Playing)
            }

            val change = assertNotNull(harness.pendingEntry(5))
            assertTrue(change.attempts >= 1)
            assertTrue(change.nextAttemptAt > harness.clock.now().toEpochMilliseconds() - 1)
            assertEquals("playing", harness.entry(5)?.status)
            assertEquals(null, harness.failure())
        }

    @Test
    fun anOutcomeThisAppDoesNotKnowIsTreatedAsDeferred() =
        harnessTest { harness ->
            harness.pushing({ "from_the_future" to null }) {
                harness.repository.readGame(5)
                harness.repository.setStatus(5, LibraryStatus.Playing)
            }

            val change =
                assertNotNull(harness.pendingEntry(5), "data is never dropped for an outcome this app does not know")
            assertEquals(change.revision, change.sentRevision, "and the server may hold it, so the mark stays")
            assertTrue(change.attempts >= 1)
            assertTrue(
                harness.reports.sumOf { it.second.unmatched } >= 1,
                "it is counted as an answer that said too little",
            )
            assertEquals(null, harness.failure())
        }

    @Test
    fun aGameThatIsNotFoundIsRevertedWithAGameNotAddableNotice() =
        harnessTest { harness ->
            harness.pushing({ "rejected" to "game_not_found" }) {
                harness.repository.readGame(5)
                harness.repository.setStatus(5, LibraryStatus.Playing)
            }

            assertNull(harness.pendingEntry(5))
            assertNull(harness.entry(5), "the server never had it, so it is gone")
            assertEquals(LibraryFailure.GameNotAddable, harness.failure())
            assertEquals(
                GameStanding.NotInLibrary,
                harness.repository.memory.value.games[5]
                    ?.standing,
            )
        }

    @Test
    fun aFullLibraryRevertsAndRefreshesTheLimits() =
        harnessTest { harness ->
            harness.signInAndSync()
            val overviews = harness.backend.count("GET overview")
            harness.goOffline()
            harness.repository.readGame(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(5.seconds)
            harness.backend.outcome = { "rejected" to "library_full" }
            harness.goOnline()
            harness.pass(LONG_WAIT / 20)

            assertNull(harness.entry(5))
            assertEquals(LibraryFailure.LibraryFull(5000), harness.failure())
            assertEquals(overviews + 1, harness.backend.count("GET overview"), "a cap rejection refreshes the limits")
        }

    @Test
    fun aRejectedRevertGoesBackToTheServersStateWhenTheServerHadTheGame() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(5, "backlog")
            harness.pushing({ "rejected" to "invalid_status" }) {
                harness.repository.readGame(5)
                harness.repository.setStatus(5, LibraryStatus.Playing)
            }

            assertEquals("backlog", harness.entry(5)?.status)
            assertEquals(LibraryFailure.ChangeNotSaved, harness.failure())
        }

    @Test
    fun aListLimitDeletesTheLocalListItsGamesAndTheirChanges() =
        harnessTest { harness ->
            var id = ""
            harness.pushing({ if (it.kind == "list") "rejected" to "list_limit_reached" else null }) {
                id = harness.repository.createList("Mine", null)
                harness.repository.readGame(5)
                harness.settle()
                harness.repository.setOnList(id, 5, true)
            }

            assertNull(harness.list(id))
            assertNull(harness.item(id, 5))
            assertEquals(0, harness.pendingRows().size)
            assertEquals(LibraryFailure.ListLimit(50), harness.failure())
        }

    @Test
    fun aListThatWasDeletedMeansTheRenameIsGone() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.pushing({ if (it.kind == "list") "rejected" to "list_deleted" else null }) {
                harness.repository.editList(LIST_A, "Other", null)
            }

            assertNull(harness.list(LIST_A))
            assertEquals(LibraryFailure.ListGone, harness.failure())
        }

    @Test
    fun aGameOnAListThatIsNotFoundDeletesTheLocalList() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.pushing({ if (it.kind == "list_item") "rejected" to "list_not_found" else null }) {
                harness.repository.readGame(5)
                harness.repository.setOnList(LIST_A, 5, true)
            }

            assertNull(harness.list(LIST_A), "an unknown list is dropped with its games")
            assertNull(harness.item(LIST_A, 5))
            assertEquals(LibraryFailure.ListGone, harness.failure())
        }

    @Test
    fun aFullListRevertsTheGameAndNamesTheList() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.pushing({ if (it.kind == "list_item") "rejected" to "list_full" else null }) {
                harness.repository.readGame(5)
                harness.repository.setOnList(LIST_A, 5, true)
            }

            assertNull(harness.item(LIST_A, 5))
            assertNotNull(harness.list(LIST_A))
            assertEquals(LibraryFailure.ListFull("Mine", 1000), harness.failure())
        }

    @Test
    fun theGamesOfAllListsBeingFullRevertsTheGame() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.pushing({ if (it.kind == "list_item") "rejected" to "list_items_full" else null }) {
                harness.repository.readGame(5)
                harness.repository.setOnList(LIST_A, 5, true)
            }

            assertNull(harness.item(LIST_A, 5))
            assertEquals(LibraryFailure.ListItemsFull(5000), harness.failure())
        }

    @Test
    fun onlyTheLastRejectionOfARunPostsANotice() =
        harnessTest { harness ->
            harness.pushing({ "rejected" to if (it.igdbGameId == 6L) "list_full" else "game_not_found" }) {
                harness.repository.readGame(5)
                harness.repository.readGame(6)
                harness.repository.setStatus(5, LibraryStatus.Playing)
                harness.repository.setStatus(6, LibraryStatus.Playing)
            }

            assertTrue(harness.failure() != null)
            assertNull(harness.entry(5))
            assertNull(harness.entry(6))
        }
}
