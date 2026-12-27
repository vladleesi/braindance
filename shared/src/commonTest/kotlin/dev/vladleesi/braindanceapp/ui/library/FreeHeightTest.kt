// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

/** The room an empty or failed block centres in, and the one moment it may wait for it (M-A). */
class FreeHeightTest {
    @Test
    fun theBlockWaitsOnlyForTheFirstLayout() {
        assertEquals(Dp.Unspecified, freeHeightOf(measured = null, kept = Dp.Unspecified, laidOut = false))
    }

    @Test
    fun aBlockBelowTheFoldNeverStaysHiddenAfterTheGridHasLaidOut() {
        // The header is taller than the window, so the block was never on screen at the top and nothing was measured.
        assertEquals(0.dp, freeHeightOf(measured = null, kept = Dp.Unspecified, laidOut = true))
    }

    @Test
    fun whatWasMeasuredStandsWhileTheTopOfTheBlockIsNotOnScreen() {
        assertEquals(120.dp, freeHeightOf(measured = null, kept = 120.dp, laidOut = true))
        assertEquals(80.dp, freeHeightOf(measured = 80.dp, kept = 120.dp, laidOut = true))
    }
}
