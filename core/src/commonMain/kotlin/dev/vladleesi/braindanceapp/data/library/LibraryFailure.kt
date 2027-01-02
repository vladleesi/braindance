// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** Why a change did not save, as the player is told. The backend's own messages are never shown. */
sealed interface LibraryFailure {
    /** The backend could not be reached, or its answer was lost and the change did not show on the server. */
    data object Network : LibraryFailure

    data object TooManyRequests : LibraryFailure

    /** The backend or IGDB could not do it now. */
    data object Unavailable : LibraryFailure

    /**
     * A log was saved without its start and finish dates, which would have put the finish before the start. Only the
     * Android and iOS apps say it: they learn it from the sync, after their editor closed.
     */
    data object DatesNotSaved : LibraryFailure

    /**
     * The server refused a change that waited to be sent, or ignored a log for a game that is gone. The change was
     * dropped, so trying again cannot help. Only the Android and iOS apps say it, for the same reason.
     */
    data object ChangeNotSaved : LibraryFailure

    /** IGDB does not know the game. */
    data object GameNotAddable : LibraryFailure

    /** The list is unknown, deleted, or another account's. */
    data object ListGone : LibraryFailure

    /** [games] is the account's cap, or null when it is not known. */
    data class LibraryFull(
        val games: Int?,
    ) : LibraryFailure

    data class ListFull(
        val listName: String?,
        val gamesPerList: Int?,
    ) : LibraryFailure

    data class ListItemsFull(
        val listGamesTotal: Int?,
    ) : LibraryFailure

    data class ListLimit(
        val lists: Int?,
    ) : LibraryFailure

    /** Anything else, such as an answer this app cannot read. */
    data object Other : LibraryFailure
}
