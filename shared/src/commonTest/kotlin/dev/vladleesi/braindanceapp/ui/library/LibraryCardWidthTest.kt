// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.components.PagedGridCardWidth
import dev.vladleesi.braindanceapp.ui.components.columnsFor
import dev.vladleesi.braindanceapp.ui.components.pageContentWidth
import dev.vladleesi.braindanceapp.ui.components.pageGutter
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
        // The page column of a 390 dp phone is 358 dp, and the grid's own column gap counts between the covers.
        val column = pageContentWidth(availableWidth = 390.dp, gutter = pageGutter())
        assertEquals(3, columnsFor(column, games.compact))
        assertEquals(2, columnsFor(column, games.scaledForText(2f).compact))
    }
}
