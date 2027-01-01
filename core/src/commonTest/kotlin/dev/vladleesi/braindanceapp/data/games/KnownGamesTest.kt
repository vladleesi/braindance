// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.games

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class KnownGamesTest {
    private val known = KnownGames()

    @Test
    fun aGameIsKnownAsItWasShownLast() {
        assertNull(known[7])
        known.remember(7L, "Old name", "https://example.com/old.webp")
        known.remember(7L, "New name", null)
        assertEquals(said("New name", null), known[7].said())
    }

    @Test
    fun aGameWithoutANameIsNotKnownAndDoesNotReplaceOneThatIs() {
        known.remember(7L, " ", "https://example.com/cover.webp")
        assertNull(known[7])
        known.remember(7L, "Name", "")
        known.remember(7L, "", null)
        assertEquals(said("Name", null), known[7].said())
    }

    @Test
    fun theOldestGameIsForgottenPastTheLimitAndOneShownAgainIsNew() {
        for (id in 1L..KnownGames.CAPACITY) known.remember(id, "Game $id", null)
        known.remember(1L, "Game 1", null)
        known.remember(KnownGames.CAPACITY + 1L, "One more", null)
        assertNotNull(known[1])
        assertNull(known[2])
        assertNotNull(known[3])
    }

    @Test
    fun aCardThatSaysNothingOfThePictureKeepsWhatIsKnown() {
        known.remember(7L, "Name", null, hasBackdrop = false, status = "early_access")
        known.remember(7L, "Name", null)
        assertEquals(said("Name", null, hasBackdrop = false, status = "early_access"), known[7].said())
        known.remember(7L, "Name", null, hasBackdrop = true)
        assertEquals(said("Name", null, hasBackdrop = true), known[7].said(), "the game left early access")
    }

    @Test
    fun anAdultGameHasNoCover() {
        known.remember(7L, "Name", "https://example.com/cover.webp", adult = true)
        assertEquals(said("Name", null, adult = true), known[7].said())
    }
}
