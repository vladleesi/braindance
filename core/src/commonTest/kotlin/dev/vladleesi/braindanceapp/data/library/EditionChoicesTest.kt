// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val COMPLETE = EditionOption(11, "Complete Edition")
private val DELUXE = EditionOption(12, "Deluxe Edition")

class EditionChoicesTest {
    @Test
    fun aGameWithEditionsOffersThemAfterTheBaseGame() {
        assertEquals(
            EditionRow.Choice(listOf(COMPLETE, DELUXE), chosen = null, unlisted = null),
            EditionChoices.row(shown = null, editions = listOf(COMPLETE, DELUXE), saved = null, chosen = null),
        )
        assertEquals(
            EditionRow.Choice(listOf(COMPLETE, DELUXE), chosen = 12, unlisted = null),
            EditionChoices.row(shown = null, editions = listOf(COMPLETE, DELUXE), saved = null, chosen = 12),
        )
    }

    @Test
    fun noEditionsAndNothingSavedIsNoRow() {
        assertNull(EditionChoices.row(shown = null, editions = emptyList(), saved = null, chosen = null))
    }

    @Test
    fun aLogOfAnEditionsPageNamesIt() {
        assertEquals(
            EditionRow.Fixed(COMPLETE),
            EditionChoices.row(shown = COMPLETE, editions = listOf(COMPLETE, DELUXE), saved = 12, chosen = 12),
        )
    }

    @Test
    fun aSavedEditionThatIsNotListedIsStillTheChoice() {
        assertEquals(
            EditionRow.Choice(listOf(COMPLETE), chosen = 99, unlisted = 99),
            EditionChoices.row(shown = null, editions = listOf(COMPLETE), saved = 99, chosen = 99),
        )
        assertEquals(
            EditionRow.Choice(emptyList(), chosen = 99, unlisted = 99),
            EditionChoices.row(shown = null, editions = emptyList(), saved = 99, chosen = 99),
        )
        assertEquals(
            EditionRow.Choice(listOf(COMPLETE), chosen = null, unlisted = 99),
            EditionChoices.row(shown = null, editions = listOf(COMPLETE), saved = 99, chosen = null),
        )
    }
}
