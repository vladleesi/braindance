// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.useWriterConnection
import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.analytics.failingAnalytics
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * What the offline library reports to visit counting, from the sync and never from a press: a `library_add`,
 * `list_create` or `make_public` once the server confirmed the change and the device committed the answer, and nothing
 * for a refusal, a retry whose first answer was lost, an Undo, a status change of a game that was in the library, a
 * change that came from another device, a list made private, or a rename.
 */
class OfflineLibraryAnalyticsTest {
    private val analytics = RecordingAnalytics()

    private fun added(status: String) = "library_add" to mapOf("status" to status)

    private val created = "list_create" to emptyMap<String, String>()
    private val madePublic = "make_public" to mapOf("content_type" to "list")

    private fun reported() = analytics.reported

    private suspend fun Harness.stopCommitting() =
        inspect { database, _, _ ->
            database.useWriterConnection { connection ->
                connection.usePrepared(
                    "CREATE TRIGGER no_commit BEFORE DELETE ON pending_changes WHEN old.entity_key = '6' " +
                        "BEGIN SELECT RAISE(ABORT, 'full'); END",
                ) { it.step() }
            }
        }

    private suspend fun Harness.commitAgain() =
        inspect { database, _, _ ->
            database.useWriterConnection { connection ->
                connection.usePrepared("DROP TRIGGER no_commit") { it.step() }
            }
        }

    private fun Harness.loseTheFirstAnswer() {
        backend.script = { route, index -> if (route == "POST sync" && index == 1) Scripted.LostAfterApply else null }
    }

    @Test
    fun anAddMadeOfflineIsReportedOnceWhenTheServerConfirmsItAndNotBefore() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()

            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(30.seconds)
            assertEquals(emptyList(), reported(), "the press and the failed tries are not the confirmation")

            harness.goOnline()
            harness.pass(LONG_WAIT)
            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(listOf(added("playing")), reported())

            harness.repository.refreshNow()
            harness.pass(LONG_WAIT)
            assertEquals(listOf(added("playing")), reported(), "later syncs add nothing")
        }

    @Test
    fun aGameAddedAndMovedBeforeItWasSentIsOneAddWithTheLastStatus() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.pass(30.seconds)

            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(listOf(added("completed")), reported())
        }

    @Test
    fun anAddToTheWishlistIsReportedWithTheWishlist() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)

            harness.repository.setStatus(5, LibraryStatus.Wishlist)
            harness.pass(LONG_WAIT)

            assertEquals(listOf(added("wishlist")), reported())
        }

    @Test
    fun aStatusChangeOfAGameThatWasInTheLibraryReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.backend.game(5)
            harness.backend.game(6)
            harness.backend.serverSetStatus(5, "playing")
            harness.backend.serverSetStatus(6, "wishlist")
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.readGame(6)

            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.repository.setStatus(6, LibraryStatus.Backlog)
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "completed", 6L to "backlog"), harness.backend.liveEntries())
            assertEquals(emptyList(), reported())
        }

    @Test
    fun aRemovalAndTheUndoOfItReportNothingWhetherTheRemovalWasAnsweredOrStillOnItsWay() =
        harnessTest(analytics = analytics) { harness ->
            harness.backend.game(5)
            harness.backend.game(6)
            harness.backend.serverSetStatus(5, "playing")
            harness.backend.serverSetStatus(6, "wishlist")
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.readGame(6)

            // The server has the removal when the player takes it back.
            harness.repository.removeFromCollection(5)
            harness.pass(LONG_WAIT / 10)
            assertTrue(5L !in harness.backend.liveEntries(), "the removal was answered")
            harness.repository.undo(checkNotNull(harness.repository.notice.value).id)
            harness.pass(LONG_WAIT / 10)
            assertEquals("playing", harness.backend.liveEntries()[5L], "the Undo put it back")

            // The removal is on its way when the player takes it back.
            val held = harness.hold("POST sync", harness.backend.count("POST sync") + 1)
            harness.repository.removeFromWishlist(6)
            harness.pass(1.seconds)
            harness.repository.undo(checkNotNull(harness.repository.notice.value).id)
            held.complete(Unit)
            harness.pass(LONG_WAIT / 10)
            assertEquals("wishlist", harness.backend.liveEntries()[6L], "the Undo put it back")

            assertEquals(emptyList(), reported())
        }

    @Test
    fun anAddThatIsPressedAgainAfterARemovalIsAnAddAndOneThatIsPressedAfterAnUndoIsToo() =
        harnessTest(analytics = analytics) { harness ->
            harness.backend.game(5)
            harness.backend.serverSetStatus(5, "playing")
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.removeFromCollection(5)
            harness.pass(LONG_WAIT / 10)
            harness.repository.undo(checkNotNull(harness.repository.notice.value).id)
            harness.pass(LONG_WAIT / 10)
            assertEquals(emptyList(), reported())

            harness.repository.removeFromCollection(5)
            harness.pass(LONG_WAIT / 10)
            harness.repository.setStatus(5, LibraryStatus.Backlog)
            harness.pass(LONG_WAIT / 10)

            assertEquals(listOf(added("backlog")), reported(), "a press is an add, as on the web")
        }

    @Test
    fun aRefusedAddReportsNothingAndADeferredOneIsReportedWhenItIsFinallyConfirmed() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.backend.unknownGames += 5
            harness.backend.unavailableGames += 6
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.repository.setStatus(6, LibraryStatus.Playing)
            harness.pass(LONG_WAIT / 10)
            assertEquals(emptyList(), reported(), "refused, and deferred: nothing was judged")

            harness.backend.unavailableGames.clear()
            harness.pass(LONG_WAIT)

            assertEquals(listOf(added("playing")), reported())
            assertTrue(6L in harness.backend.liveEntries() && 5L !in harness.backend.liveEntries())
        }

    @Test
    fun aRetryWhoseFirstAnswerWasLostIsFoundDoneAndReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.loseTheFirstAnswer()

            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.passUntilRuns(2)
            harness.pass(LONG_WAIT / 10)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries(), "the server applied the first send")
            assertEquals(0, harness.pendingRows().size, "the retry settled it")
            assertEquals(emptyList(), reported())
        }

    @Test
    fun aPushWhoseCommitFailsReportsNothingAndTheLaterRetryReportsNothingEither() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.readGame(6)
            // The second game of the batch fails to settle, after the first one did: the whole answer is not kept.
            harness.stopCommitting()

            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.repository.setStatus(6, LibraryStatus.Playing)
            harness.pass(30.seconds)

            assertEquals(
                mapOf(5L to "playing", 6L to "playing"),
                harness.backend.liveEntries(),
                "the server applied both",
            )
            assertNotNull(harness.pendingEntry(5), "the device kept both: the answer was not committed")
            assertEquals(emptyList(), reported(), "nothing is reported before the commit")

            harness.commitAgain()
            harness.pass(LONG_WAIT)
            assertEquals(0, harness.pendingRows().size)
            assertEquals(emptyList(), reported(), "found done by the retry, so it is not reported later")
        }

    @Test
    fun anEventLostBetweenTheCommitAndTheReportIsNotRepeatedAfterARestart() =
        harnessTest(
            analytics = failingAnalytics(),
        ) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(30.seconds)
            harness.goOnline()
            harness.pass(LONG_WAIT)
            assertEquals(0, harness.pendingRows().size, "committed although the report failed")
            assertNotNull(harness.entry(5))

            harness.stop()
            harness.start()
            harness.signInAndSync()
            harness.pass(LONG_WAIT)

            assertEquals(0, harness.pendingRows().size)
            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
        }

    @Test
    fun anAnalyticsThatThrowsNeverBreaksTheSyncOrTheNextOne() =
        harnessTest(
            analytics = failingAnalytics(),
        ) { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.passUntilRuns(2)
            harness.repository.setStatus(6, LibraryStatus.Wishlist)
            harness.pass(LONG_WAIT)

            assertEquals(mapOf(5L to "playing", 6L to "wishlist"), harness.backend.liveEntries())
            assertEquals(0, harness.pendingRows().size)
            assertTrue(harness.reports.all { (_, report) -> report.outcome == RunOutcome.Finished }, "no run failed")
        }

    @Test
    fun aListMadeOfflineAndMadePublicIsReportedAsCreatedThenPublicAndOnlyOnce() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.goOffline()

            val id = harness.repository.createList("Secret co-op list", "Notes")
            harness.repository.setListPublic(id, true)
            harness.pass(30.seconds)
            assertEquals(emptyList(), reported())

            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(listOf(created, madePublic), reported())
            assertTrue(reported().none { (_, parameters) -> parameters.values.any { "Secret" in it || id in it } })
            harness.repository.refreshNow()
            harness.pass(LONG_WAIT)
            assertEquals(2, reported().size, "later syncs add nothing")
        }

    @Test
    fun aPrivateListThatIsMadePublicLaterIsReportedOnlyThen() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            val id = harness.repository.createList("Co-op", null)
            harness.pass(LONG_WAIT)
            assertEquals(listOf(created), reported())

            harness.repository.setListPublic(id, true)
            harness.pass(LONG_WAIT)

            assertEquals(listOf(created, madePublic), reported())
        }

    @Test
    fun aRenameAMovedGameAPrivateListAndAPublicListMadePublicAgainReportNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.backend.serverCreateList(LIST_A, "A")
            harness.backend.serverCreateList(LIST_B, "B")
            harness.backend.serverSetListPublic(LIST_B, true)
            harness.signInAndSync()

            harness.repository.editList(LIST_A, "Renamed", null)
            harness.repository.setListPublic(LIST_B, false)
            harness.pass(LONG_WAIT)
            assertEquals(false, harness.backend.listIsPublic(LIST_B))
            assertEquals(emptyList(), reported(), "a rename and a list made private")

            harness.repository.setListPublic(LIST_B, true)
            harness.pass(LONG_WAIT)
            assertEquals(listOf(madePublic), reported(), "public again after the server held it as private")
        }

    @Test
    fun aListWhoseCreateAnswerWasLostIsFoundDoneAndReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.loseTheFirstAnswer()

            harness.repository.createList("Co-op", null)
            harness.passUntilRuns(2)
            harness.pass(LONG_WAIT / 10)

            assertEquals(1, harness.backend.listCount(), "the server made it on the first send")
            assertEquals(0, harness.pendingRows().size)
            assertEquals(emptyList(), reported())
        }

    @Test
    fun whatAnotherDeviceDidReportsNothing() =
        harnessTest(analytics = analytics) { harness ->
            harness.signInAndSync()
            harness.backend.game(5)
            harness.backend.serverSetStatus(5, "playing")
            harness.backend.serverCreateList(LIST_A, "A")
            harness.backend.serverSetListPublic(LIST_A, true)

            harness.repository.refreshNow()
            harness.pass(LONG_WAIT)

            assertEquals("playing", harness.entry(5)?.status)
            assertNull(harness.list(LIST_B))
            assertEquals(emptyList(), reported())
        }
}
