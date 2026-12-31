// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.games.Platform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val PC = Platform(6, "PC (Microsoft Windows)")
private val PLAYSTATION = Platform(167, "PlayStation 5")
private val XBOX = Platform(169, "Xbox Series X|S")
private val SWITCH = Platform(130, "Nintendo Switch")

private fun digital(vararg places: String) = OwnedCopy("digital", places.toList())

private fun subscription(vararg places: String) = OwnedCopy("subscription", places.toList())

private val everyStore = CopyPlace.entries.filter { it.kind == CopyKind.Digital }
private val everyService = CopyPlace.entries.filter { it.kind == CopyKind.Subscription }

class CopyRulesTest {
    @Test
    fun theSameKindChosenAgainClearsTheCopy() {
        assertNull(CopyRules.chooseKind(digital("steam"), CopyKind.Digital))
        assertEquals(OwnedCopy("physical", emptyList()), CopyRules.chooseKind(null, CopyKind.Physical))
    }

    @Test
    fun anotherKindKeepsNoPlaces() {
        assertEquals(subscription(), CopyRules.chooseKind(digital("steam", "other"), CopyKind.Subscription))
        assertEquals(
            OwnedCopy("borrowed", emptyList()),
            CopyRules.chooseKind(subscription("game_pass"), CopyKind.Borrowed),
        )
    }

    @Test
    fun aPlacePickedFirstSetsItsKind() {
        assertEquals(digital("steam"), CopyRules.togglePlace(null, CopyPlace.Steam))
        assertEquals(subscription("game_pass"), CopyRules.togglePlace(null, CopyPlace.GamePass))
    }

    @Test
    fun placesStandInTheOrderTheyAreOfferedAndLeaveOneByOne() {
        val both = CopyRules.togglePlace(digital("epic"), CopyPlace.Steam)

        assertEquals(digital("steam", "epic"), both)
        assertEquals(digital("steam"), CopyRules.togglePlace(both, CopyPlace.EpicGames))
        assertEquals(digital(), CopyRules.togglePlace(digital("steam"), CopyPlace.Steam))
    }

    @Test
    fun aPlaceThisAppDoesNotKnowStays() {
        assertEquals(digital("steam", "battlenet"), CopyRules.togglePlace(digital("battlenet"), CopyPlace.Steam))
    }

    @Test
    fun theStoresAreThoseOfTheGamesPlatforms() {
        assertEquals(everyStore, CopyRules.offeredPlaces(null, listOf(PC, PLAYSTATION, XBOX, SWITCH)))
        assertEquals(
            listOf(CopyPlace.PlayStationStore, CopyPlace.OtherStore),
            CopyRules.offeredPlaces(digital(), listOf(PLAYSTATION)),
        )
        assertEquals(
            listOf(CopyPlace.Steam, CopyPlace.Gog, CopyPlace.EpicGames, CopyPlace.OtherStore),
            CopyRules.offeredPlaces(null, listOf(Platform(14, "Mac"))),
        )
        assertEquals(
            listOf(CopyPlace.Steam, CopyPlace.Gog, CopyPlace.OtherStore),
            CopyRules.offeredPlaces(null, listOf(Platform(3, "Linux"))),
        )
        assertEquals(
            listOf(CopyPlace.NintendoEShop, CopyPlace.OtherStore),
            CopyRules.offeredPlaces(null, listOf(Platform(41, "Wii U"))),
        )
        assertEquals(listOf(CopyPlace.OtherStore), CopyRules.offeredPlaces(null, listOf(Platform(16, "Amiga"))))
    }

    @Test
    fun aGameWithoutPlatformsOffersEveryPlace() {
        assertEquals(everyStore, CopyRules.offeredPlaces(null, emptyList()))
        assertEquals(everyService, CopyRules.offeredPlaces(subscription(), emptyList()))
    }

    @Test
    fun aSavedStoreThatNoLongerFitsStillShows() {
        assertEquals(
            listOf(CopyPlace.Steam, CopyPlace.PlayStationStore, CopyPlace.OtherStore),
            CopyRules.offeredPlaces(digital("steam"), listOf(PLAYSTATION)),
        )
    }

    @Test
    fun theServicesAreThoseOfTheGamesPlatforms() {
        assertEquals(
            listOf(CopyPlace.PlayStationPlus, CopyPlace.EaPlay, CopyPlace.UbisoftPlus, CopyPlace.OtherService),
            CopyRules.offeredPlaces(subscription(), listOf(PLAYSTATION)),
        )
        assertEquals(
            listOf(CopyPlace.GamePass, CopyPlace.EaPlay, CopyPlace.UbisoftPlus, CopyPlace.OtherService),
            CopyRules.offeredPlaces(subscription(), listOf(PC, XBOX)),
        )
        assertEquals(listOf(CopyPlace.OtherService), CopyRules.offeredPlaces(subscription(), listOf(SWITCH)))
    }

    @Test
    fun aPhysicalABorrowedAndAnUnknownCopyHaveNoPlaces() {
        for (kind in listOf("physical", "borrowed", "leased")) {
            assertEquals(emptyList(), CopyRules.offeredPlaces(OwnedCopy(kind, emptyList()), listOf(PC)), kind)
        }
    }
}
