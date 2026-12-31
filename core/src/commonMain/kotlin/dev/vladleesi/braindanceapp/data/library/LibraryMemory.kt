// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/**
 * Everything the repository knows, with the changes still on their way to the server already applied, so a screen shows
 * what the player did at once. Counts that an overview may already hold a change of are shown as that overview gave
 * them, until the next one. [revision] grows when pages may be behind: on the web when the overview says that the
 * library changed, and on phones with every change of the stored library.
 */
data class LibraryMemory(
    val userId: String?,
    val summary: LibrarySummary?,
    val games: Map<Long, GameRecord>,
    val revision: Long,
    /** Which page rows still show the date they were read with. */
    val datesCurrentFrom: DatesCurrentFrom,
    /** Grows when an import saved games, or may have, beside the open pages, which then check the overview. */
    val importRevision: Long = 0,
) {
    companion object {
        val Empty =
            LibraryMemory(
                userId = null,
                summary = null,
                games = emptyMap(),
                revision = 0,
                datesCurrentFrom = DatesCurrentFrom.Empty,
            )
    }
}
