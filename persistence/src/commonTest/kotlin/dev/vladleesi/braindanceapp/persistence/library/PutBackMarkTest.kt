// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.SyncChangeResult
import dev.vladleesi.braindanceapp.data.library.SyncResponse
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * When the store knows that the server held a game the player then put back with Undo. A removal that was pressed while
 * the add was still on its way was not known to be held when it was pressed, so the answer to the removal says it.
 */
class PutBackMarkTest {
    private fun entryResult(
        outcome: String,
        removed: Boolean = false,
    ) = SyncChangeResult(
        kind = "entry",
        igdbGameId = GAME,
        outcome = outcome,
        entry = entryOf(GAME, if (removed) null else "playing", removed = removed, version = if (removed) 2 else 1),
    )

    /** An add removed while it is on its way, and then the removal sent and answered with [removal]. */
    private suspend fun LibraryStore.removedWhileTheAddWasOnItsWay(removal: SyncChangeResult) {
        setStatus(GAME, "playing", null)
        val add = nextBatch(1) { _, _ -> true }
        removeEntry(GAME)
        applyResults(add, SyncResponse(listOf(entryResult("applied"))))
        applyResults(nextBatch(1) { _, _ -> true }, SyncResponse(listOf(removal)))
    }

    /** What a batch with the game after an Undo may count, or null when it may count nothing. */
    private suspend fun LibraryStore.afterUndo(): CountingRead? {
        setStatus(GAME, "completed", null, undoOfRemoval = true)
        makeAllDue()
        val batch = nextBatch(1) { _, _ -> true }
        return batch.readOf(batch.single())
    }

    @Test
    fun aRemovalTheServerAnsweredMeansItHeldTheGameSoItsUndoIsMarked() =
        storeTest { store, _, _ ->
            store.removedWhileTheAddWasOnItsWay(entryResult("applied", removed = true))

            assertNull(store.afterUndo(), "nothing of the Undo's batch may be counted")
        }

    @Test
    fun aRefusedRemovalRecordsNothing() =
        storeTest { store, _, _ ->
            store.removedWhileTheAddWasOnItsWay(
                SyncChangeResult(kind = "entry", igdbGameId = GAME, outcome = "rejected", error = "invalid_status"),
            )

            assertNotNull(store.afterUndo(), "the Undo is a change like any other")
        }

    @Test
    fun aDeferredRemovalRecordsNothing() =
        storeTest { store, _, _ ->
            store.removedWhileTheAddWasOnItsWay(
                SyncChangeResult(kind = "entry", igdbGameId = GAME, outcome = "deferred"),
            )

            assertNotNull(store.afterUndo(), "the Undo is a change like any other")
        }

    private companion object {
        const val GAME = 5L
    }
}
