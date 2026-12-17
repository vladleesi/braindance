// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.components.PagedGridCardWidth
import kotlin.test.Test
import kotlin.test.assertEquals

/** A larger text size gives the covers more room, so a title is not broken in the middle of a word (L-j). */
class LibraryCardWidthTest {
    private val games = PagedGridCardWidth.Games

    @Test
    fun theWidthIsUnchangedAtTheDefaultTextSizeAndBelow() {
        assertEquals(games, games.scaledForText(1f))
        assertEquals(games, games.scaledForText(0.85f), "a smaller text size never makes the covers narrower")
    }

    @Test
    fun theWidthFollowsHalfOfAGrowthInTheTextSize() {
        assertEquals(PagedGridCardWidth(compact = 150.dp, large = 225.dp), games.scaledForText(2f))
        assertEquals(PagedGridCardWidth(compact = 115.dp, large = 172.5.dp), games.scaledForText(1.3f))
    }

    @Test
    fun aPhoneShowsTwoCoversAcrossAtDoubleTextNotThree() {
        // The page column of a 390 dp phone is 358 dp: three covers of at least 100 dp, two of at least 150 dp.
        val columns = { minWidth: Float -> (358f / minWidth).toInt() }
        assertEquals(3, columns(games.compact.value))
        assertEquals(2, columns(games.scaledForText(2f).compact.value))
    }
}
