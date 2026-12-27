// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * One run, or one deleted list, can report every game of a library at its cap: 5,000 shelf dates and 5,000 list dates.
 * The actor stamps them in one step while it serves nothing else, so the step must cost what the keys cost and not
 * their square.
 */
class DatesCurrentFromCostTest {
    private val entryKeys = (1L..GAMES).toSet()
    private val itemKeys = (1L..GAMES).map { ListGameKey(LIST, it) }.toSet()

    private fun bestOf(
        tries: Int,
        step: () -> Unit,
    ): Duration {
        var best = Duration.INFINITE
        repeat(tries) {
            val mark = TimeSource.Monotonic.markNow()
            step()
            best = minOf(best, mark.elapsedNow())
        }
        return best
    }

    @Test
    fun stampingEveryGameOfALibraryAtItsCapTakesNothingLikeTheSquareOfTheKeys() {
        var stamped = DatesCurrentFrom.Empty
        val best = bestOf(TRIES) { stamped = DatesCurrentFrom.Empty.stamped(entryKeys, itemKeys) }

        assertEquals(GAMES.toInt(), stamped.entries.size)
        assertEquals(GAMES.toInt(), stamped.listItems.getValue(LIST).size)
        assertTrue(best < BOUND, "10,000 keys took $best, which grows with the square of the keys")
    }

    @Test
    fun stampingAgainOnAFullMemoryKeepsEveryKeyAndOnlyRaisesTheOnesNamed() {
        val full = DatesCurrentFrom.Empty.stamped(entryKeys, itemKeys)
        val again = full.stamped(setOf(1L, 2L), setOf(ListGameKey(LIST, 3L), ListGameKey("other", 4L)))

        assertEquals(full.sequence + 1, again.sequence)
        assertEquals(again.sequence, again.entry(1L))
        assertEquals(full.entry(3L), again.entry(3L), "a key that is not named keeps its point")
        assertEquals(again.sequence, again.listItem(LIST, 3L))
        assertEquals(full.listItem(LIST, 4L), again.listItem(LIST, 4L))
        assertEquals(again.sequence, again.listItem("other", 4L))
        assertEquals(GAMES.toInt(), again.listItems.getValue(LIST).size)
        assertEquals(GAMES.toInt(), full.listItems.getValue(LIST).size, "the memory it came from is not changed")
    }

    private companion object {
        const val GAMES = 5_000L
        const val LIST = "list"
        const val TRIES = 3
        val BOUND = 60.milliseconds
    }
}
