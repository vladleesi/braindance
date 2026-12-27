// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

/** Which version of the cover's plate a game gets, the same as the web app gives it. */
class PlateVariantTest {
    @Test
    fun aGameGetsTheSameVersionWhateverItsKeyAndThreeGamesGetThree() {
        assertEquals(plateVariant("1942"), plateVariant("gct-1942"))
        assertEquals(plateVariant("1942"), plateVariant("lib-1942"))
        // The web app's checks: games 3, 4 and 5 get the first, second and third version.
        assertEquals(listOf(0, 1, 2), listOf("3", "4", "5").map(::plateVariant))
    }
}
