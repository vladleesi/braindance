// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a session end lost, counted or not, and how losses add up when more than one ends before the player looks. */
class LostChangesTest {
    @Test
    fun nothingLostIsNotAnythingToTellAbout() {
        assertFalse(LostChanges.None.any)
        assertEquals(LostChanges(), LostChanges.None)
    }

    @Test
    fun aCountAnUncountedLossAndAnUnreadableCopyEachAreSomethingToTellAbout() {
        assertTrue(LostChanges(count = 1).any)
        assertTrue(LostChanges(uncounted = true).any)
        assertTrue(LostChanges(unreadable = true).any)
    }

    @Test
    fun addingKeepsEveryPartOfBothLosses() {
        val sum = LostChanges(count = 2) + LostChanges(count = 3, uncounted = true) + LostChanges(unreadable = true)

        assertEquals(LostChanges(count = 5, uncounted = true, unreadable = true), sum)
    }

    @Test
    fun anUncountedLossIsNeverDroppedByAddingACountedOne() {
        assertTrue((LostChanges(uncounted = true) + LostChanges(count = 4)).uncounted)
        assertTrue((LostChanges(count = 4) + LostChanges(uncounted = true)).uncounted)
        assertEquals(LostChanges(count = 4), LostChanges.None + LostChanges(count = 4))
    }

    @Test
    fun theWebsOutboxLosesNothingAndStaysThatWay() {
        assertEquals(LostChanges.None, LibraryOutbox.None.lost.value)
        LibraryOutbox.None.acknowledgeLost()
        assertEquals(LostChanges.None, LibraryOutbox.None.lost.value)
    }
}
