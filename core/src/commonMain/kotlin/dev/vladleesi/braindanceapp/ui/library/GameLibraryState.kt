// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus

/** What a game's library buttons show. */
sealed interface GameLibraryState {
    /** The session or the game's standing is being read: placeholders. */
    data object Unknown : GameLibraryState

    /** Nobody is signed in: both buttons lead to sign-in. */
    data object SignedOut : GameLibraryState

    /** The standing could not be read, so the buttons offer to try again. */
    data object Failed : GameLibraryState

    data object NotInLibrary : GameLibraryState

    data object OnWishlist : GameLibraryState

    /** In the collection with [status], or without a label for a status this app does not know. */
    data class InCollection(
        val status: LibraryStatus?,
    ) : GameLibraryState
}

/** One of the player's lists a game is on: its [id], for its address, and its [name]. */
data class GameOnList(
    val id: String,
    val name: String,
)
