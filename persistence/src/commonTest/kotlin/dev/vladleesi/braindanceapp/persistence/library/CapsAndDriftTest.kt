// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class CapsAndDriftTest {
    @Test
    fun theLimitsAreAskedForAtFirstSyncOnRefreshAfterAHourAndAfterACapRejection() =
        harnessTest { harness ->
            harness.signInAndSync()
            assertEquals(1, harness.backend.count("GET overview"), "at the first sync")
            assertEquals(5000, harness.syncState().capsGames)

            harness.repository.readGame(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(30.seconds)
            assertEquals(1, harness.backend.count("GET overview"), "an ordinary run does not ask")

            harness.repository.refreshNow()
            assertEquals(2, harness.backend.count("GET overview"), "a pull to refresh asks")

            harness.pass(30.seconds)
            harness.repository.foreground()
            harness.pass(30.seconds)
            assertEquals(2, harness.backend.count("GET overview"))
            harness.pass(1.hours)
            harness.repository.foreground()
            harness.pass(30.seconds)
            assertEquals(3, harness.backend.count("GET overview"), "after an hour")
        }

    @Test
    fun aCountThatDriftedStartsOneResyncADay() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            assertEquals(1, harness.syncState().generation)

            // The server holds a game that the change feed never delivers.
            harness.backend.serverSilentSetStatus(2, "playing")
            harness.repository.refreshNow()
            harness.pass(30.seconds)

            assertEquals(2, harness.syncState().generation, "the mismatch started a full resync")
            assertNotNull(harness.entry(2), "and the resync found the game")
            assertEquals(false, harness.syncState().resyncing)

            // A second mismatch within a day is not chased again.
            harness.inspect { db, _, _ -> db.entries().delete(2) }
            harness.backend.serverSilentSetStatus(3, "playing")
            harness.repository.refreshNow()
            harness.pass(30.seconds)
            assertEquals(2, harness.syncState().generation)
            assertNull(harness.entry(3))

            harness.pass(25.hours)
            harness.repository.refreshNow()
            harness.pass(30.seconds)
            assertEquals(3, harness.syncState().generation, "a day later it may")
        }

    @Test
    fun gameFactsAreReadAgainWithAFullResyncOnceAWeek() =
        harnessTest { harness ->
            harness.backend.game(1, "Old name")
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            assertEquals("Old name", harness.game(1)?.name)
            // Facts change on the server without a change in the feed.
            harness.backend.game(1, "New name")

            harness.pass(6.days)
            harness.repository.foreground()
            harness.pass(1.minutes)
            assertEquals("Old name", harness.game(1)?.name, "not yet a week")
            assertEquals(1, harness.syncState().generation)

            harness.pass(2.days)
            harness.repository.foreground()
            harness.pass(1.minutes)

            assertEquals(2, harness.syncState().generation)
            assertEquals("New name", harness.game(1)?.name)
        }

    @Test
    fun noDriftIsChasedWhileChangesWait() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.readGame(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(10.seconds)
            harness.backend.outcome = { "deferred" to null }
            harness.goOnline()
            harness.backend.serverSilentSetStatus(9, "playing")

            harness.repository.refreshNow()
            harness.pass(1.minutes)

            assertEquals(1, harness.syncState().generation)
        }
}
