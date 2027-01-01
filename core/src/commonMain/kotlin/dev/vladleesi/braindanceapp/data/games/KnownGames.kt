// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.games

/**
 * The games the app showed last, so a game's page can draw its top before its details arrive. They are public facts
 * about games and belong to no account. They live in memory only, for the newest [CAPACITY] games. Call it from the
 * main thread.
 */
class KnownGames {
    private val games = mutableMapOf<Long, KnownGame>()

    /** The game [id] as it was shown last, or null when it was not shown or was forgotten since. */
    operator fun get(id: Long): KnownGame? = games[id]

    /**
     * Remembers what a card says of the game [id]. One without a [name] is left out, because a page could not head
     * itself with it. A card that says nothing about the picture and the status, as those of the library and of
     * profiles, keeps what is known of them.
     */
    fun remember(
        id: Long,
        name: String,
        coverUrl: String?,
        adult: Boolean = false,
        hasBackdrop: Boolean? = null,
        status: String? = null,
    ) {
        if (name.isBlank()) return
        // Taken out first, so that a game shown again counts as the newest.
        val before = games.remove(id).takeIf { hasBackdrop == null && status == null }
        games[id] =
            KnownGame(
                name = name,
                coverUrl = coverUrl?.takeIf { it.isNotBlank() && !adult },
                adult = adult,
                hasBackdrop = hasBackdrop ?: before?.hasBackdrop,
                status = status ?: before?.status,
            )
        if (games.size > CAPACITY) games.remove(games.keys.first())
    }

    companion object {
        const val CAPACITY = 500
    }
}
