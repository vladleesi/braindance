// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.SyncChangeResult
import dev.vladleesi.braindanceapp.data.library.SyncResponse
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/**
 * Every order, up to six steps, of the player's presses and the sync's requests and answers on one game, against the
 * documented rule of "Where each action is reported" in `docs/analytics.md`, which the oracle states with its own
 * state and not with the store's marks. The hand-picked rows of `OfflineLibraryCountingRulesTest` missed a hole twice.
 *
 * The rule: the server making the entry is an add when the change it answers comes from the player's own press from
 * outside the library. An Undo of a removal is not an add, whatever the player did before the next sync, when the phone
 * knew the server held the game when the removal was pressed (its last answer said so), or the server answered the
 * removal as applied, or the game on the shelf was one that such an Undo had put back and the player has not added by
 * hand since. When the phone did not know that, such as an add made offline, removed and put back, the Undo
 * stands for that add and counts like it. A request that finds the entry there, and one that is deferred, make nothing.
 */
class EveryOrderOfPressesTest {
    private enum class Press(
        val letter: Char,
    ) {
        Add('A'),
        Remove('R'),
        Undo('U'),
        Send('B'),
        SendDeferred('F'),
        Answer('E'),
    }

    /** One game's life in the store, a server that answers it, and what the rule says must have been counted. */
    private class Game(
        private val store: LibraryStore,
        private val id: Long,
        private val heldAtStart: Boolean,
    ) {
        private var serverStatus: String? = null
        private var serverVersion = 0L
        private var serverAddedAt = 0L

        /** What the phone knows: whether the last answer it got said that the server holds the game. */
        private var knownToHold = false

        /** Whether the player's last removal was of a game the server held, in the words of the rule. */
        private var lastRemovalWasOfHeld = false

        /** Whether the change the player's last press left waiting is an Undo's, and not an add by hand. */
        private var fromUndo = false
        private var onItsWay: Triple<SentBatch, SyncResponse, Boolean>? = null

        var expected = 0
        var actual = 0

        private fun entry() =
            entryOf(
                id,
                serverStatus,
                removed = serverStatus == null,
                version = serverVersion,
                addedAt = Instant.fromEpochMilliseconds(serverAddedAt).toString(),
            )

        private suspend fun send(deferred: Boolean) {
            store.makeAllDue()
            val batch = store.nextBatch(1) { _, _ -> true }
            if (batch.isEmpty()) return
            val change = batch.single()
            if (deferred) {
                onItsWay =
                    Triple(batch, SyncResponse(listOf(SyncChangeResult("entry", id, outcome = "deferred"))), false)
                return
            }
            var outcome = "applied"
            if (change.removed) {
                if (serverStatus == null) {
                    outcome = "ignored"
                } else {
                    serverStatus = null
                    serverVersion += 1
                }
            } else {
                if (serverStatus == null) {
                    // The server makes the entry now.
                    if (!fromUndo || !lastRemovalWasOfHeld) expected += 1
                    serverAddedAt = change.modifiedAt
                }
                serverStatus = "playing"
                serverVersion += 1
            }
            val response = SyncResponse(listOf(SyncChangeResult("entry", id, outcome = outcome, entry = entry())))
            onItsWay = Triple(batch, response, change.removed && outcome == "applied")
        }

        private suspend fun answer() {
            val (batch, response, removedHeldGame) = onItsWay ?: return
            onItsWay = null
            actual += store.applyResults(batch, response).counted.size
            val result = response.results.single()
            if (result.outcome != "deferred") knownToHold = result.entry?.removed == false
            if (removedHeldGame) lastRemovalWasOfHeld = true
        }

        suspend fun press(press: Press) {
            // Time passes between two steps, as it does between two presses.
            delay(STEP_MILLIS)
            when (press) {
                Press.Add -> {
                    store.setStatus(id, "playing", null)
                    fromUndo = false
                }
                Press.Remove -> {
                    store.removeEntry(id)
                    // A game that Undo put back stays one that the server held, until the player adds it by hand.
                    lastRemovalWasOfHeld = knownToHold || (fromUndo && lastRemovalWasOfHeld)
                }
                Press.Undo -> {
                    store.setStatus(id, "playing", null, undoOfRemoval = true)
                    fromUndo = true
                }
                Press.Send -> send(deferred = false)
                Press.SendDeferred -> send(deferred = true)
                Press.Answer -> answer()
            }
        }

        suspend fun play(order: List<Press>) {
            if (heldAtStart) {
                // The server holds the game, as an add that was sent and answered earlier.
                press(Press.Add)
                press(Press.Send)
                press(Press.Answer)
                expected = 0
                actual = 0
            }
            order.forEach { press(it) }
            // Whatever is still waiting or on its way is sent and answered, so that nothing is left uncounted.
            while (onItsWay != null || store.pendingCount() > 0) {
                press(Press.Answer)
                press(Press.Send)
            }
        }
    }

    /** Every order of at most [length] steps that the player and the sync can take, from the shelf or from outside. */
    private fun orders(
        length: Int,
        onShelf: Boolean,
    ): List<List<Press>> {
        val all = ArrayList<List<Press>>()

        fun extend(
            order: List<Press>,
            onShelf: Boolean,
            canUndo: Boolean,
            onItsWay: Boolean,
            waiting: Boolean,
        ) {
            if (order.isNotEmpty()) all += order
            if (order.size == length) return
            if (onShelf) {
                extend(order + Press.Remove, false, true, onItsWay, true)
            } else {
                extend(order + Press.Add, true, false, onItsWay, true)
                if (canUndo) extend(order + Press.Undo, true, false, onItsWay, true)
            }
            if (onItsWay) {
                extend(order + Press.Answer, onShelf, canUndo, false, waiting)
            } else if (waiting) {
                extend(order + Press.Send, onShelf, canUndo, true, false)
                extend(order + Press.SendDeferred, onShelf, canUndo, true, true)
            }
        }
        extend(emptyList(), onShelf, false, false, false)
        return all
    }

    // Two tests, so that each start has the test framework's minute to itself on a slow machine.
    @Test
    fun everyOrderCountsRightFromTheShelf() = everyOrderCountsRight(heldAtStart = true)

    @Test
    fun everyOrderCountsRightFromOutsideTheLibrary() = everyOrderCountsRight(heldAtStart = false)

    private fun everyOrderCountsRight(heldAtStart: Boolean): TestResult =
        storeTest { store, _, _ ->
            val orders = orders(MAX_STEPS, onShelf = heldAtStart)
            val wrong = ArrayList<String>()
            orders.forEachIndexed { index, order ->
                val game = Game(store, id = index + 1L, heldAtStart)
                game.play(order)
                if (game.actual != game.expected) {
                    val text = order.joinToString("") { it.letter.toString() }
                    wrong += "$text: expected ${game.expected}, counted ${game.actual}"
                }
            }

            assertEquals(
                emptyList(),
                wrong,
                "of ${orders.size} orders (A add by hand, R remove, U Undo, B send, F send deferred, E answer)",
            )
        }

    private companion object {
        const val MAX_STEPS = 6
        const val STEP_MILLIS = 10L
    }
}
