// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The record as the Android actual keeps it in the theme's preferences. */
class ChangelogSeenAndroidTest {
    @Test
    fun nothingKeptReadsAsNothingOpenedAndAVersionKeptIsRead() {
        assertNull(changelogSeenIn(FakePreferences()).version)
        val seen = changelogSeenIn(FakePreferences(mapOf(CHANGELOG_SEEN_KEY to "0.40.0")))
        assertEquals("0.40.0", seen.version)
        assertFalse(seen.isNew("0.40.0"))
    }

    @Test
    fun aValueThatIsNotTextReadsAsNothingOpenedInsteadOfThrowing() {
        for (stored in listOf<Any>(5, true, 1.5f, 3L, setOf("0.40.0"))) {
            val seen = changelogSeenIn(FakePreferences(mapOf(CHANGELOG_SEEN_KEY to stored)))
            assertNull(seen.version, "for $stored")
            assertTrue(seen.isNew("0.40.0"))
        }
    }

    @Test
    fun theVersionIsSavedUnderTheKeyOnceAndTheNextStartReadsIt() {
        val preferences = FakePreferences()
        val seen = changelogSeenIn(preferences)
        seen.markSeen("0.40.0")
        seen.markSeen("0.40.0")
        assertEquals(listOf<Pair<String, String?>>(CHANGELOG_SEEN_KEY to "0.40.0"), preferences.writes)
        assertEquals("0.40.0", changelogSeenIn(preferences).version)
        assertEquals(1, preferences.applies, "applied, so the tap does not wait for the disk")
        assertEquals(0, preferences.commits)
    }
}
