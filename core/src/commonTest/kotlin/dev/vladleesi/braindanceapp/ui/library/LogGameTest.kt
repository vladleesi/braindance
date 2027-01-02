// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.data.games.Platform
import dev.vladleesi.braindanceapp.data.library.EditionOption
import dev.vladleesi.braindanceapp.ui.game.GameDetails
import dev.vladleesi.braindanceapp.ui.game.GamePlayTimes
import dev.vladleesi.braindanceapp.ui.game.GameRelations
import dev.vladleesi.braindanceapp.ui.game.PlayTime
import dev.vladleesi.braindanceapp.ui.game.PlayTimeLabel
import dev.vladleesi.braindanceapp.ui.game.SelectedVariant
import dev.vladleesi.braindanceapp.ui.game.VersionOption
import dev.vladleesi.braindanceapp.ui.game.VersionSelector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val VERSIONS =
    VersionSelector(
        options =
            listOf(
                VersionOption(id = 7, label = null, kind = GameKind.GAME),
                VersionOption(id = 11, label = "Deluxe Edition", kind = GameKind.EDITION, year = 2019),
                VersionOption(id = 12, label = "Deluxe Edition", kind = GameKind.EDITION, year = 2021),
                VersionOption(id = 13, label = "Ultimate Edition", kind = GameKind.EDITION, year = 2020),
                VersionOption(id = 14, label = "Patch 2", kind = GameKind.UPDATE),
            ),
        selectedId = 7,
    )

private val DETAILS =
    GameDetails(
        id = 7,
        name = "Control",
        summary = "",
        storyline = "",
        coverImageUrl = "cover",
        backdrop = null,
        releaseDate = null,
        platforms = emptyList(),
        releasePlatforms =
            listOf(Platform(6, "PC (Microsoft Windows)"), Platform(null, "PlayStation"), Platform(167, " ")),
        stores = emptyList(),
        genres = emptyList(),
        relations = GameRelations(versions = VERSIONS),
        playTimes = GamePlayTimes(listOf(PlayTime(PlayTimeLabel.Main, 18, 0.5f))),
    )

class LogGameTest {
    @Test
    fun theEditionsAreThoseOfThePillsWithoutTheUpdates() {
        val game = DETAILS.toLogGame()

        assertEquals(7L, game.id)
        assertEquals(
            listOf(
                EditionOption(11, "Deluxe Edition", 2019),
                EditionOption(12, "Deluxe Edition", 2021),
                EditionOption(13, "Ultimate Edition"),
            ),
            game.editions,
        )
        assertNull(game.shownEdition)
        assertEquals(listOf(Platform(6, "PC (Microsoft Windows)")), game.platforms)
        assertEquals(18L, game.mainStoryHours)
    }

    @Test
    fun anEditionsPageNamesItsEdition() {
        val game =
            DETAILS
                .copy(
                    selectedVariant = SelectedVariant(13, "Control: Ultimate Edition", GameKind.EDITION),
                    relations = GameRelations(versions = VERSIONS.copy(selectedId = 13)),
                ).toLogGame()

        assertEquals(13L, game.id)
        assertEquals(EditionOption(13, "Ultimate Edition"), game.shownEdition)
    }

    @Test
    fun anEditionThatCameWithoutItsGameStillNamesItself() {
        val game =
            DETAILS
                .copy(
                    id = 13,
                    name = "Control: Ultimate Edition",
                    relations = GameRelations(),
                    isEditionOrUpdate = true,
                ).toLogGame()

        assertEquals(EditionOption(13, "Control: Ultimate Edition"), game.shownEdition)
    }

    @Test
    fun aGameWithoutVersionsOrAMainStoryTimeHasNeither() {
        val game = DETAILS.copy(relations = GameRelations(), playTimes = null).toLogGame()

        assertEquals(emptyList(), game.editions)
        assertNull(game.mainStoryHours)
    }
}
