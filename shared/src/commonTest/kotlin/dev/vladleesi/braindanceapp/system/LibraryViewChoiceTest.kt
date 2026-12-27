// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryViewChoiceTest {
    @Test
    fun theChoiceStartsAsTheDeviceKeptItAndSavesNothingForIt() {
        val saved = mutableListOf<LibraryViewMode>()
        val choice = LibraryViewChoice(LibraryViewMode.List) { saved += it }
        assertEquals(LibraryViewMode.List, choice.mode)
        assertEquals(emptyList(), saved)
    }

    @Test
    fun aNewChoiceIsSavedOnceAndTheSameOneIsNot() {
        val saved = mutableListOf<LibraryViewMode>()
        val choice = LibraryViewChoice(LibraryViewMode.Grid) { saved += it }
        choice.choose(LibraryViewMode.Grid)
        assertEquals(emptyList(), saved)
        choice.choose(LibraryViewMode.List)
        choice.choose(LibraryViewMode.List)
        assertEquals(LibraryViewMode.List, choice.mode)
        assertEquals(listOf(LibraryViewMode.List), saved)
        choice.choose(LibraryViewMode.Grid)
        assertEquals(listOf(LibraryViewMode.List, LibraryViewMode.Grid), saved)
        assertEquals(LibraryViewMode.Grid, choice.mode)
    }
}
