// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

object EditionChoices {
    /**
     * The row for a log whose page shows [shown], an edition or update, or null for the game itself, which has
     * [editions]. [saved] is the edition the server holds and [chosen] the one the player has picked. Null when there
     * is no row.
     */
    fun row(
        shown: EditionOption?,
        editions: List<EditionOption>,
        saved: Long?,
        chosen: Long?,
    ): EditionRow? {
        if (shown != null) return EditionRow.Fixed(shown)
        val unlisted = saved?.takeIf { id -> editions.none { it.id == id } }
        if (editions.isEmpty() && unlisted == null) return null
        return EditionRow.Choice(editions, chosen, unlisted)
    }
}
