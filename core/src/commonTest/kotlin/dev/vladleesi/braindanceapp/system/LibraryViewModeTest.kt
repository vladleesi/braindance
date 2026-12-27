// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryViewModeTest {
    @Test
    fun theKeyIsTheOneTheWebAppUses() {
        assertEquals("braindance.libraryView", LIBRARY_VIEW_KEY)
    }

    @Test
    fun theGridIsTheDefaultForAMissingOrUnknownValue() {
        assertEquals(LibraryViewMode.Grid, LibraryViewMode.restore(null))
        assertEquals(LibraryViewMode.Grid, LibraryViewMode.restore(""))
        assertEquals(LibraryViewMode.Grid, LibraryViewMode.restore("table"))
        assertEquals(LibraryViewMode.Grid, LibraryViewMode.restore("LIST"))
        assertEquals(LibraryViewMode.Grid, LibraryViewMode.restore("list "))
    }

    @Test
    fun everyModeRestoresFromWhatItStores() {
        for (mode in LibraryViewMode.entries) assertEquals(mode, LibraryViewMode.restore(mode.storedValue))
        assertEquals(LibraryViewMode.List, LibraryViewMode.restore("list"))
        assertEquals(LibraryViewMode.Grid, LibraryViewMode.restore("grid"))
    }
}
