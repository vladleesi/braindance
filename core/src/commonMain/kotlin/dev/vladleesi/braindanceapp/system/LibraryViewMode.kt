// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

/** The key the Library's view is kept under in the app's preferences, and in the web app's too. */
const val LIBRARY_VIEW_KEY = "braindance.libraryView"

/** How the Library shows its games: as covers in a grid, or as one row for each. */
enum class LibraryViewMode(
    val storedValue: String,
) {
    Grid("grid"),
    List("list"),
    ;

    companion object {
        /** The saved mode, or the grid for a value that is missing or that no version of the app wrote. */
        fun restore(stored: String?): LibraryViewMode = entries.firstOrNull { it.storedValue == stored } ?: Grid
    }
}
