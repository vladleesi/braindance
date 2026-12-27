// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class TouchTargetAndroidTest {
    @Test
    fun androidAsksFor48Dp() {
        assertEquals(48.dp, platformTouchTarget)
    }
}
