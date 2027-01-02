// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * When the offline library counts an add, and when it must not: a press of the player's own that makes the game on the
 * server is an add, and an Undo that puts back what the player removed is not, whatever the player does between the
 * Undo and the sync, and however the requests and the presses interleave. A game that another device had added and
 * this one had not pulled is not an add either. The rows are the ones of the review of the first version, which counted
 * an Undo as an add, and did not count adds that the Undo of an add the server never held had made.
 */
class OfflineLibraryCountingRulesTest {
    private val analytics = RecordingAnalytics()

    private fun added(status: String) = "library_add" to mapOf("status" to status)

    private val created = "list_create" to emptyMap<String, String>()
    private val madePublic = "make_public" to mapOf("content_type" to "list")

    /** The server holds game 5, and this phone has taken it off the shelf and sent that. */
    private suspend fun Harness.removedOnTheServer() {
        backend.game(5)
        backend.serverSetStatus(5, "playing")
        signInAndSync()
        repository.readGame(5)
        repository.removeFromCollection(5)
        pass(LONG_WAIT / 10)
        check(5L !in backend.liveEntries()) { "the removal reached the server" }
    }

    /** The process ends and starts again with the same account signed in and the same file. */
    private fun Harness.restart() {
        stop()
        start()
        pass(30.seconds)
    }

    private fun Harness.undo() = repository.undo(checkNotNull(repository.notice.value).id)

    @Test
    fun aStatusChangeRightAfterAnUndoOfASentRemovalReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            harness.undo()
            harness.pass(1.seconds)

            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "completed"), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun anUndoAndAStatusChangeMadeOfflineReportNothingWhenTheNetworkReturns() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            harness.goOffline()
            harness.undo()
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.pass(30.seconds)

            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "completed"), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun anUndoOnItsWayThenAStatusChangeReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            val held = harness.hold("POST sync", harness.backend.count("POST sync") + 1)
            harness.undo()
            harness.pass(3.seconds)

            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.pass(100.milliseconds)
            held.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "completed"), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun anUndoOnItsWayThenARemovalReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            val held = harness.hold("POST sync", harness.backend.count("POST sync") + 1)
            harness.undo()
            harness.pass(3.seconds)

            harness.repository.removeFromCollection(5)
            harness.pass(100.milliseconds)
            held.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals(emptyMap(), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun aPressMadeWhileAnUndoIsOnItsWayChangesNothingAboutThatRequest() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            val held = harness.hold("POST sync", harness.backend.count("POST sync") + 1)
            harness.undo()
            harness.pass(3.seconds)

            // Both end the mark of the game, and neither reaches the request that is already on its way.
            harness.repository.removeFromCollection(5)
            harness.repository.setStatus(5, LibraryStatus.Backlog)
            harness.pass(100.milliseconds)
            held.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "backlog"), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported, "the Undo's request made the game, and the press followed it")
        }

    @Test
    fun anAddOnItsWayThenRemovedAndPutBackIsOneAdd() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.pass(60.seconds)
            val held = harness.hold("POST sync", harness.backend.count("POST sync") + 1)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(3.seconds)

            harness.repository.removeFromCollection(5)
            harness.undo()
            harness.pass(100.milliseconds)
            held.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(listOf(added("playing")), analytics.reported)
        }

    @Test
    fun anAddOnItsWayThenRemovedBothAnsweredAndThenUndoneIsOneAddInAll() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.pass(60.seconds)
            val held = harness.hold("POST sync", harness.backend.count("POST sync") + 1)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(3.seconds)
            // The removal is pressed while the add is on its way, so the device does not yet know the server holds it.
            harness.repository.removeFromCollection(5)
            harness.pass(500.milliseconds)
            held.complete(Unit)
            harness.pass(3.seconds)
            assertEquals(emptyMap(), harness.backend.liveEntries(), "the add and the removal both reached the server")
            assertEquals(listOf(added("playing")), analytics.reported)

            harness.undo()
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(listOf(added("playing")), analytics.reported, "the Undo is no second add")
        }

    @Test
    fun anUndoPressedWhileTheRemovalOfAnAddThatWasOnItsWayIsOnItsWayIsOneAddInAll() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.pass(60.seconds)
            val requests = harness.backend.count("POST sync")
            val add = CompletableDeferred<Unit>()
            val removal = CompletableDeferred<Unit>()
            harness.backend.gate = { route, index ->
                if (route == "POST sync" && index == requests + 1) add.await()
                if (route == "POST sync" && index == requests + 2) removal.await()
            }
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(3.seconds)
            // Pressed while the add is on its way, so the device does not know yet that the server holds the game.
            harness.repository.removeFromCollection(5)
            harness.pass(200.milliseconds)
            add.complete(Unit)
            harness.pass(200.milliseconds)
            assertEquals(requests + 2, harness.backend.count("POST sync"), "the removal is on its way")
            assertEquals(listOf(added("playing")), analytics.reported)

            harness.undo()
            harness.pass(200.milliseconds)
            removal.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(listOf(added("playing")), analytics.reported, "the Undo is no second add")
        }

    @Test
    fun aMarkLeftByTheUndoOfAGameTheServerNeverHeldDoesNotSuppressALaterAddByHand() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(30.seconds)
            harness.repository.removeFromCollection(5)
            harness.pass(1.seconds)
            harness.undo()
            harness.pass(30.seconds)
            harness.goOnline()
            harness.pass(LONG_WAIT)
            assertEquals(listOf(added("playing")), analytics.reported, "the one add, counted although Undo was pressed")

            harness.repository.removeFromCollection(5)
            harness.pass(LONG_WAIT / 10)
            harness.repository.setStatus(5, LibraryStatus.Backlog)
            harness.pass(LONG_WAIT / 10)

            assertEquals(listOf(added("playing"), added("backlog")), analytics.reported)
        }

    @Test
    fun anAddWhoseAnswerWasLostIsNotCountedWhenTheFeedDeliveredTheGameBeforeItIsMovedAcross() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.backend.script = { route, _ -> if (route == "POST sync") Scripted.LostAfterApply else null }
            harness.repository.setStatus(5, LibraryStatus.Wishlist)
            harness.pass(8.seconds)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.backend.script = { _, _ -> null }
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported, "the feed told the device that the server held the game")
        }

    @Test
    fun anAddMadeOfflineThenRemovedAndPutBackIsOneAddWhenTheNetworkReturns() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(30.seconds)
            harness.repository.removeFromCollection(5)
            harness.pass(1.seconds)
            harness.undo()
            harness.pass(30.seconds)

            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(listOf(added("playing")), analytics.reported)
        }

    @Test
    fun anAddMadeOfflineTriedAndThenMovedOfflineIsOneAddWithTheLastStatus() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(30.seconds)
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.pass(30.seconds)

            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(listOf(added("completed")), analytics.reported)
        }

    @Test
    fun aRemovalUndoneAndRemovedAgainAndThenAddedByHandIsOneAdd() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            harness.undo()
            harness.pass(LONG_WAIT / 10)
            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries(), "the Undo reached the server")
            harness.repository.removeFromCollection(5)
            harness.pass(LONG_WAIT / 10)
            assertEquals(emptyMap(), harness.backend.liveEntries(), "and so did the second removal")
            assertEquals(emptyList(), analytics.reported)

            harness.repository.setStatus(5, LibraryStatus.Backlog)
            harness.pass(LONG_WAIT / 10)

            assertEquals(listOf(added("backlog")), analytics.reported)
        }

    @Test
    fun aRemovalAndAnAddByHandBeforeAnySyncReportNothingForAGameTheServerHeld() =
        harnessTest(analytics = analytics) { harness ->
            harness.backend.game(5)
            harness.backend.serverSetStatus(5, "playing")
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.removeFromCollection(5)
            harness.pass(500.milliseconds)

            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "completed"), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported, "the server held it all the time")
        }

    @Test
    fun theMarksOfOneAccountDoNotReachTheNext() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            harness.goOffline()
            harness.undo()
            harness.pass(3.seconds)
            harness.signOut()
            harness.goOnline()
            harness.pass(LONG_WAIT)

            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.setStatus(5, LibraryStatus.Backlog)
            harness.pass(LONG_WAIT)

            assertEquals(listOf(added("backlog")), analytics.reported)
        }

    @Test
    fun anAddThatWaitedAcrossARestartIsReportedOnceWhenTheServerConfirmsIt() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(30.seconds)

            harness.restart()
            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(listOf(added("playing")), analytics.reported)
        }

    @Test
    fun aListMadeAndMadePublicWhileOfflineIsReportedOnceAfterARestart() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.goOffline()
            val id = harness.repository.createList("A", null)
            harness.repository.setListPublic(id, true)
            harness.pass(30.seconds)

            harness.restart()
            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(true, harness.backend.listIsPublic(id))
            assertEquals(listOf(created, madePublic), analytics.reported)
        }

    @Test
    fun aListMadePublicWhileOfflineIsReportedOnceAfterARestart() =
        harnessTest(analytics = analytics) { harness ->
            harness.backend.serverCreateList(LIST_A, "A")
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.setListPublic(LIST_A, true)
            harness.pass(30.seconds)

            harness.restart()
            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(true, harness.backend.listIsPublic(LIST_A))
            assertEquals(listOf(madePublic), analytics.reported)
        }

    @Test
    fun anUndoThatWasNotSentBeforeARestartCountsAsAnAddTheOneKnownOverCount() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            harness.goOffline()
            harness.undo()
            harness.pass(3.seconds)

            // Undo is remembered in memory only, so the next start cannot tell the put-back game from a new add.
            harness.restart()
            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(listOf(added("playing")), analytics.reported)
        }

    @Test
    fun anAddOfAGameAnotherDeviceHadAddedAndThisOneHadNotPulledReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.backend.game(5)
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.backend.serverSetStatus(5, "playing")
            harness.pass(10.seconds)

            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "completed"), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun aListMadeOfflineTriedAndThenMadePublicOfflineIsReportedAsCreatedAndPublic() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.goOffline()
            val id = harness.repository.createList("A", null)
            harness.pass(30.seconds)
            harness.repository.setListPublic(id, true)
            harness.pass(30.seconds)

            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(true, harness.backend.listIsPublic(id))
            assertEquals(listOf(created, madePublic), analytics.reported)
        }

    @Test
    fun aRenameOfAListAnotherDeviceMadePublicReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.backend.serverCreateList(LIST_A, "A")
            harness.signInAndSync()
            harness.backend.serverSetListPublic(LIST_A, true)
            harness.pass(10.seconds)

            harness.repository.editList(LIST_A, "B", null)
            harness.pass(LONG_WAIT)

            assertEquals(true, harness.backend.listIsPublic(LIST_A))
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun aRenameSentWithAChoiceOfPublicForAListThatWasPublicAlreadyReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.backend.serverCreateList(LIST_A, "A")
            harness.backend.serverSetListPublic(LIST_A, true)
            harness.signInAndSync()
            harness.goOffline()

            harness.repository.editList(LIST_A, "B", null)
            harness.repository.setListPublic(LIST_A, true)
            harness.pass(30.seconds)
            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals("B", harness.backend.listName(LIST_A))
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun aRemovalUndoneRemovedAgainAndUndoneBeforeTheNextSyncReportsNothingOffline() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            harness.goOffline()
            harness.undo()
            harness.pass(1.seconds)
            harness.repository.removeFromCollection(5)
            harness.pass(1.seconds)
            harness.undo()
            harness.pass(10.seconds)

            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun aRemovalUndoneRemovedAgainAndUndoneWithinTheDebounceReportsNothingOnline() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            harness.undo()
            harness.pass(500.milliseconds)
            harness.repository.removeFromCollection(5)
            harness.pass(500.milliseconds)
            harness.undo()
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun anUndoThatFailedToSendThenRemovedAndUndoneAgainReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.removedOnTheServer()
            harness.goOffline()
            harness.undo()
            harness.pass(30.seconds)
            harness.repository.removeFromCollection(5)
            harness.pass(1.seconds)
            harness.undo()
            harness.pass(30.seconds)

            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(emptyList(), analytics.reported)
        }
}
