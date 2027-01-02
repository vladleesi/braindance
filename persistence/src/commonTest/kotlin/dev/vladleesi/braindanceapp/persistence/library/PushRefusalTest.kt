// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.SyncChange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * What a whole-request refusal of `POST /sync` does, by status and code (decision S5). The backend answers every 4xx
 * before it writes anything, so nothing was applied. A request the server cannot take at all keeps every change and
 * fails the run, while a change it refuses on its own is isolated or, for a code about the change itself, dropped.
 */
class PushRefusalTest {
    private val statuses = listOf(5L, 6L, 7L)

    /** Three changes made while offline, then the server refusing as [refuse] says, and an ordinary one after that. */
    private suspend fun Harness.threeChanges(refuse: (List<SyncChange>) -> Scripted?) {
        signInAndSync()
        statuses.forEach { repository.readGame(it) }
        goOffline()
        statuses.forEach { repository.setStatus(it, LibraryStatus.Playing) }
        pass(3.seconds)
        backend.refuseBatch = refuse
        goOnline()
    }

    private suspend fun Harness.assertKeptWithBackoff(label: String) {
        assertEquals(1, backend.count("POST sync"), "$label: one request per run")
        assertEquals(statuses.toSet(), pendingRows().map { it.entityKey.toLong() }.toSet(), "$label: all kept")
        assertTrue(pendingRows().all { it.sentRevision == it.revision }, "$label: still marked, nothing was learned")
        assertEquals(SyncStatus.Failed(LibraryFailure.Other, 3), repository.status.value, "$label: the run failed")
        assertNull(failure(), "$label: no notice about a change")
        assertTrue(backend.count("GET changes") >= 2, "$label: the pull still ran")
    }

    private fun wholeRequestRefusalTest(
        label: String,
        refusal: Scripted,
    ) = harnessTest { harness ->
        harness.threeChanges { refusal }
        assertEquals(SyncResult.Failed(LibraryFailure.Other), harness.repository.refreshNow(), label)
        harness.assertKeptWithBackoff(label)
        harness.pass(3.seconds)
        assertEquals(1, harness.backend.count("POST sync"), "$label: not again within the backoff")
        harness.backend.refuseBatch = { null }
        harness.pass(LONG_WAIT / 10)
        assertEquals(0, harness.pendingRows().size, "$label: sent once the server takes it")
        assertEquals(statuses.toSet(), harness.backend.liveEntries().keys)
    }

    @Test
    fun anUnsupportedMediaTypeKeepsEveryChange() =
        wholeRequestRefusalTest("415", Scripted.Status(415, "unsupported_media_type"))

    @Test
    fun aBadRequestKeepsEveryChange() = wholeRequestRefusalTest("400 bad_request", Scripted.Status(400, "bad_request"))

    @Test
    fun aBadRequestWithoutACodeKeepsEveryChange() = wholeRequestRefusalTest("400 without a code", Scripted.Gateway(400))

    @Test
    fun aForbiddenAnswerKeepsEveryChangeAndStillPulls() =
        wholeRequestRefusalTest("403", Scripted.Status(403, "forbidden"))

    @Test
    fun aBatchRefusedAsInvalidRequestIsHalvedThenTheOneChangeItRefusesIsIsolated() =
        harnessTest { harness ->
            harness.threeChanges { batch ->
                if (batch.any { it.igdbGameId == 5L }) Scripted.Status(400, "invalid_request") else null
            }
            harness.repository.refreshNow()

            assertEquals(setOf(6L, 7L), harness.backend.liveEntries().keys, "the others were sent")
            val isolated = assertNotNull(harness.pendingEntry(5), "the refused change is kept")
            assertEquals(1, isolated.attempts, "with its own backoff")
            assertNull(isolated.sentRevision, "and no mark, because nothing was applied")
            assertEquals(1, harness.pendingRows().size)
            assertTrue(harness.backend.count("GET changes") >= 2, "the pull ran in the run")
            assertNull(harness.failure())
        }

    @Test
    fun aSingleChangeRefusedAsTooLargeIsIsolatedAndTheOthersAndThePullGoOn() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(3.seconds)
            harness.backend.refuseBatch =
                { batch -> if (batch.any { it.igdbGameId == 5L }) Scripted.Status(413) else null }
            harness.backend.serverSetStatus(7, "playing")
            harness.goOnline()
            harness.repository.refreshNow()

            assertEquals(1, harness.pendingRows().size)
            assertEquals(1, assertNotNull(harness.pendingEntry(5)).attempts)
            assertEquals("playing", harness.entry(7)?.status, "the pull was not blocked by the refused change")
        }

    @Test
    fun aChangeRefusedForACodeAboutItselfIsDroppedAndTheOthersGoOn() =
        harnessTest { harness ->
            harness.threeChanges { batch ->
                if (batch.any { it.igdbGameId == 5L }) Scripted.Status(400, "invalid_status") else null
            }
            harness.pass(LONG_WAIT / 10)

            assertEquals(setOf(6L, 7L), harness.backend.liveEntries().keys)
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.entry(5), "the dropped change was taken back")
            assertEquals(
                LibraryNoticeContent.Failed(LibraryFailure.ChangeNotSaved),
                harness.repository.notice.value
                    ?.content,
            )
        }

    @Test
    fun aChangeWithAFieldTheServerDoesNotKnowWaitsAndIsNeverDropped() =
        harnessTest { harness ->
            harness.threeChanges { batch ->
                if (batch.any { it.igdbGameId == 5L }) Scripted.Status(400, "unknown_field") else null
            }
            harness.pass(LONG_WAIT)

            assertEquals(setOf(6L, 7L), harness.backend.liveEntries().keys, "the others were sent")
            assertNotNull(harness.pendingEntry(5), "the refused change is kept")
            assertEquals("playing", harness.entry(5)?.status, "and still shows")
            assertNull(harness.failure())
        }

    @Test
    fun aGatewayAnswerWithoutACodeIsAnOutageAndKeepsEverything() =
        harnessTest { harness ->
            harness.threeChanges { Scripted.Gateway(502) }
            assertEquals(SyncResult.Failed(LibraryFailure.Network), harness.repository.refreshNow())

            assertEquals(statuses.toSet(), harness.pendingRows().map { it.entityKey.toLong() }.toSet())
            assertEquals(SyncStatus.Offline(3), harness.repository.status.value)
            assertEquals(1, harness.backend.count("GET changes"), "an outage does not pull")
        }
}
