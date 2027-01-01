// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.CopyKind
import dev.vladleesi.braindanceapp.data.library.CopyPlace
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogDates
import dev.vladleesi.braindanceapp.data.library.LogVerdict
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import kotlinx.datetime.LocalDate

/**
 * One row of a pasted list or a file, as the page's reader gives it. [row] is its line or place, from 1, and [verdict]
 * the server's name of a rating. [statusFromFile] is false when the list said nothing about the status.
 */
data class ImportedRow(
    val row: Int,
    val title: String?,
    val gameId: Int?,
    val status: LibraryStatus,
    val statusFromFile: Boolean,
    val verdict: String? = null,
    val hours: Double? = null,
    val platformId: Int? = null,
    val startedOn: String? = null,
    val finishedOn: String? = null,
    val notes: String? = null,
    val noteShortened: Boolean = false,
    val ownedCopy: OwnedCopy? = null,
    val allAchievements: Boolean = false,
) {
    /** Whether the row keeps the rules of the reader and the server. One that breaks them is our mistake. */
    internal fun isValid(latestDay: LocalDate): Boolean =
        row > 0 &&
            (title != null || gameId != null) &&
            (title == null || (title.length in 1..MAX_TITLE_LENGTH && title.none { it.isISOControl() })) &&
            (gameId == null || gameId > 0) &&
            (verdict == null || LogVerdict.fromApiName(verdict) != null) &&
            (hours == null || hours in MIN_HOURS..MAX_HOURS) &&
            (notes == null || (notes.length in 1..MAX_NOTES_LENGTH && notes.none(::isRefused))) &&
            (ownedCopy == null || isKnown(ownedCopy)) &&
            LogDates.problem(startedOn, finishedOn, latestDay) == null

    private fun isRefused(character: Char): Boolean = character.isISOControl() && character !in "\n\r\t"

    private fun isKnown(copy: OwnedCopy): Boolean =
        CopyKind.fromApiName(copy.kind) != null &&
            copy.places.all { place -> CopyPlace.entries.any { it.apiName == place && it.kind.apiName == copy.kind } }

    internal companion object {
        const val MAX_TITLE_LENGTH = 200
        const val MAX_NOTES_LENGTH = 2000
        const val MIN_HOURS = 0.1
        const val MAX_HOURS = 99_999.9
    }
}
