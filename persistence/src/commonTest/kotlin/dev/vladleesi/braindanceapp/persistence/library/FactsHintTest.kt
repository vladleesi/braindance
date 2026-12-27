// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class FactsHintTest {
    private val hint =
        LibraryGameFacts(
            name = "Hades II",
            coverUrl = "https://images.igdb.com/igdb/image/upload/t_720p/co77.webp",
            release = null,
            adult = false,
        )

    @Test
    fun aGameAddedOfflineShowsTheNameAndCoverTheGamePageGave() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.remember(77, hint)
            harness.repository.readGame(77)
            harness.repository.setStatus(77, LibraryStatus.Playing)

            val entry =
                harness.repository
                    .page()
                    .value()
                    .items
                    .single()

            assertEquals("Hades II", entry.facts?.name)
            assertNotNull(entry.facts?.coverUrl)
            assertEquals(false, harness.game(77)?.fromServer)
        }

    @Test
    fun theServersFactsReplaceTheHintAndAHintNeverReplacesThem() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.remember(77, hint)
            harness.repository.readGame(77)
            harness.repository.setStatus(77, LibraryStatus.Playing)
            harness.backend.game(77, name = "Hades 2 (server)")
            harness.pass(30.seconds)

            assertEquals(
                "Hades 2 (server)",
                harness.repository
                    .page()
                    .value()
                    .items
                    .single()
                    .facts
                    ?.name,
            )
            assertEquals(true, harness.game(77)?.fromServer)

            harness.repository.remember(77, hint)
            harness.settle()

            assertEquals("Hades 2 (server)", harness.game(77)?.name)
        }

    @Test
    fun anAdultGameHintHasNoCover() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.remember(78, hint.copy(adult = true))
            harness.repository.readGame(78)
            harness.repository.setStatus(78, LibraryStatus.Playing)
            harness.settle()

            assertNull(harness.game(78)?.coverUrl)
            assertTrue(harness.game(78)?.adult == true)
        }

    @Test
    fun aGameThatIsOnlyLookedAtLeavesNothingInTheDatabase() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.remember(77, hint)
            harness.settle()

            assertNull(harness.game(77), "no row for a game the account does not hold")
        }

    @Test
    fun aGameLookedAtAndThenAddedOfflineGetsItsFactsInTheSameWrite() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.remember(77, hint)
            harness.repository.readGame(77)
            harness.settle()
            assertNull(harness.game(77))

            harness.repository.setStatus(77, LibraryStatus.Playing)
            harness.settle()

            assertEquals("Hades II", harness.game(77)?.name)
            assertNotNull(harness.entry(77))
        }

    @Test
    fun aGameThatIsAlreadyInTheLibraryKeepsItsHintAtOnce() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(77, "playing")
            harness.backend.serverForgetGame(77)
            harness.signInAndSync()
            harness.repository.remember(77, hint)
            harness.settle()

            assertEquals("Hades II", harness.game(77)?.name)
        }

    @Test
    fun endingTheSessionForgetsWhatWasLookedAt() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.remember(77, hint)
            harness.settle()
            harness.goOnline()
            harness.signInAndSync("user-b")
            harness.goOffline()
            harness.repository.readGame(77)
            harness.repository.setStatus(77, LibraryStatus.Playing)
            harness.settle()

            assertNotNull(harness.entry(77), "the second account added the game")
            assertNull(harness.game(77), "the first account's hint did not reach the second's game")
        }

    /**
     * A hint is asked for by a thread of one account and reaches the actor after another account was adopted. The
     * command carries the epoch it was made in, and the actor drops it, so the first account's game page never
     * fills the second account's library.
     */
    @Test
    fun aHintFromAnAccountThatHasEndedIsDroppedWhenItArrivesLate() =
        harnessTest { harness ->
            harness.signInAndSync()
            val first = harness.repository.currentEpoch
            harness.signInAndSync("user-b")
            harness.goOffline()

            harness.repository.rememberAt(first, 77, hint)
            harness.repository.readGame(77)
            harness.repository.setStatus(77, LibraryStatus.Playing)
            harness.settle()

            assertNotNull(harness.entry(77), "the second account added the game")
            assertNull(harness.game(77), "and the first account's late hint was not used")
        }

    @Test
    fun theMemoryOfGamesLookedAtKeepsTheLastThirtyTwo() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            (1L..33L).forEach { harness.repository.remember(it, hint.copy(name = "Game $it")) }
            harness.repository.readGame(1)
            harness.repository.readGame(33)
            harness.settle()
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.repository.setStatus(33, LibraryStatus.Playing)
            harness.settle()

            assertNull(harness.game(1), "the oldest was forgotten")
            assertEquals("Game 33", harness.game(33)?.name)
        }
}
