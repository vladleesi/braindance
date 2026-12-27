// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/**
 * Everything the repository knows, with the changes still on their way to the server already applied, so a screen shows
 * what the player did at once. [revision] grows whenever the server confirms a change.
 */
data class LibraryMemory(
    val userId: String?,
    val summary: LibrarySummary?,
    val games: Map<Long, GameRecord>,
    val revision: Long,
    /** Which page rows still show the date they were read with. */
    val datesCurrentFrom: DatesCurrentFrom,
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
