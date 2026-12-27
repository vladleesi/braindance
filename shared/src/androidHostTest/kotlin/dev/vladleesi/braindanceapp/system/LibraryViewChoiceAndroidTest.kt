// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import kotlin.test.Test
import kotlin.test.assertEquals

/** The choice as the Android actual keeps it in the theme's preferences (criterion 25). */
class LibraryViewChoiceAndroidTest {
    @Test
    fun nothingKeptReadsAsTheGridAndAListKeptAsTheList() {
        assertEquals(LibraryViewMode.Grid, libraryViewChoiceIn(FakePreferences()).mode)
        assertEquals(
            LibraryViewMode.List,
            libraryViewChoiceIn(FakePreferences(mapOf(LIBRARY_VIEW_KEY to "list"))).mode,
        )
    }

    @Test
    fun aValueThatIsNotTextReadsAsTheGridInsteadOfThrowing() {
        for (stored in listOf<Any>(5, true, 1.5f, 3L, setOf("list"))) {
            val choice = libraryViewChoiceIn(FakePreferences(mapOf(LIBRARY_VIEW_KEY to stored)))
            assertEquals(LibraryViewMode.Grid, choice.mode, "for $stored")
        }
    }

    @Test
    fun aTextNoVersionWroteReadsAsTheGrid() {
        for (stored in listOf("table", "", "LIST", "list ")) {
            val choice = libraryViewChoiceIn(FakePreferences(mapOf(LIBRARY_VIEW_KEY to stored)))
            assertEquals(LibraryViewMode.Grid, choice.mode, "for \"$stored\"")
        }
    }

    @Test
    fun aChoiceIsSavedUnderTheKeyOnceAndTheSameOneIsNot() {
        val preferences = FakePreferences()
        val choice = libraryViewChoiceIn(preferences)
        choice.choose(LibraryViewMode.Grid)
        assertEquals(emptyList<Pair<String, String?>>(), preferences.writes)
        choice.choose(LibraryViewMode.List)
        choice.choose(LibraryViewMode.List)
        assertEquals(listOf<Pair<String, String?>>(LIBRARY_VIEW_KEY to "list"), preferences.writes)
        assertEquals(LibraryViewMode.List, libraryViewChoiceIn(preferences).mode, "a second start reads it")
        choice.choose(LibraryViewMode.Grid)
        assertEquals<Pair<String, String?>>(LIBRARY_VIEW_KEY to "grid", preferences.writes.last())
        assertEquals(2, preferences.applies, "each choice is applied, so the tap does not wait for the disk")
        assertEquals(0, preferences.commits)
    }
}
