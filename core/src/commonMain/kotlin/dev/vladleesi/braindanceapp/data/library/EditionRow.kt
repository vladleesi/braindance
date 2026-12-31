// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The edition row of a log. */
sealed interface EditionRow {
    /** The log belongs to the edition its page shows, so there is nothing to choose. */
    data class Fixed(
        val edition: EditionOption,
    ) : EditionRow

    /**
     * The base game, which is null, then [editions]. [unlisted] is the saved edition when the page no longer lists it.
     */
    data class Choice(
        val editions: List<EditionOption>,
        val chosen: Long?,
        val unlisted: Long?,
    ) : EditionRow
}
