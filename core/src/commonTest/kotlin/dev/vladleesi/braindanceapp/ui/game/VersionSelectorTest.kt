// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import dev.vladleesi.braindanceapp.data.games.GameKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The year after an edition's name: shown only when another version has the same name. */
class VersionSelectorTest {
    private val base = VersionOption(1, null, GameKind.GAME, year = 2020)
    private val deluxe2023 = VersionOption(2, "Deluxe Edition", GameKind.EDITION, year = 2023)
    private val deluxe2024 = VersionOption(3, "Deluxe Edition", GameKind.EDITION, year = 2024)
    private val draft = VersionOption(4, "The Final Draft", GameKind.UPDATE, year = 2025)
    private val undated = VersionOption(5, "Deluxe Edition", GameKind.EDITION)

    @Test
    fun twoVersionsWithOneNameEachShowTheirYear() {
        val selector = VersionSelector(listOf(base, deluxe2023, deluxe2024, draft), selectedId = 1)
        assertEquals(2023, selector.yearToTellApart(deluxe2023))
        assertEquals(2024, selector.yearToTellApart(deluxe2024))
    }

    @Test
    fun aNameThatIsUniqueShowsNoYearAndNeitherDoesTheBaseGame() {
        val selector = VersionSelector(listOf(base, deluxe2023, deluxe2024, draft), selectedId = 1)
        assertNull(selector.yearToTellApart(draft))
        assertNull(selector.yearToTellApart(base))
    }

    @Test
    fun aVersionTheApiGivesNoYearShowsNone() {
        val selector = VersionSelector(listOf(base, deluxe2023, undated), selectedId = 1)
        assertNull(selector.yearToTellApart(undated))
        assertEquals(2023, selector.yearToTellApart(deluxe2023))
    }
}
