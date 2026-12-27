// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.Dimens
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopLayoutRulesTest {
    @Test
    fun theSupportingPaneFitsOnlyBesideMainContentOfTheMinimumWidth() {
        val exact = SupportingPaneMinMainWidth + Dimens.space8 + SupportingPaneWidth
        assertTrue(supportingPaneFits(exact))
        assertFalse(supportingPaneFits(exact - 1.dp))
        assertTrue(supportingPaneFits(1624.dp))
        assertFalse(supportingPaneFits(904.dp, minMainWidth = 600.dp))
    }
}
