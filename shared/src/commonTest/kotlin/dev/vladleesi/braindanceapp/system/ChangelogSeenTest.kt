// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChangelogSeenTest {
    @Test
    fun aDeviceThatOpenedNothingSeesEveryVersionAsNewAndSavesNothingForIt() {
        val saved = mutableListOf<String>()
        val seen = ChangelogSeen(null) { saved += it }
        assertTrue(seen.isNew("0.40.0"))
        assertEquals(emptyList(), saved)
    }

    @Test
    fun openingTheNotesSavesTheVersionOnceAndTheTagGoesUntilAnUpdate() {
        val saved = mutableListOf<String>()
        val seen = ChangelogSeen("0.39.0") { saved += it }
        assertTrue(seen.isNew("0.40.0"), "an update brings the tag back")
        seen.markSeen("0.40.0")
        seen.markSeen("0.40.0")
        assertEquals(listOf("0.40.0"), saved)
        assertFalse(seen.isNew("0.40.0"))
        assertTrue(seen.isNew("0.41.0"))
    }
}
