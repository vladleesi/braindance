// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import dev.vladleesi.braindanceapp.data.library.LibraryStatus

/** Where a game stands in the player's library. A game is in the collection or on the wishlist, never both. */
sealed interface GameStanding {
    data object NotInLibrary : GameStanding

    data object OnWishlist : GameStanding

    /** In the collection. [status] is null for a status this app does not know, which shows without a label. */
    data class InCollection(
        val status: LibraryStatus?,
    ) : GameStanding

    /** Whether both are in the collection, both on the wishlist, or both in neither, whatever the status. */
    fun isOnTheSameSideAs(other: GameStanding): Boolean =
        when (this) {
            is InCollection -> other is InCollection
            OnWishlist -> other == OnWishlist
            NotInLibrary -> other == NotInLibrary
        }

    companion object {
        /** The standing for a status as the backend writes it, or [NotInLibrary] when there is none. */
        fun ofApiName(apiName: String?): GameStanding =
            when (apiName) {
                null -> NotInLibrary
                LibraryStatus.Wishlist.apiName -> OnWishlist
                else -> InCollection(LibraryStatus.fromApiName(apiName))
            }
    }
}
