// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

/** Which entity a pending change is for: the key of its row, and the list and game it names. */
internal data class PendingTarget(
    val kind: String,
    val key: String,
    val listId: String?,
    val gameId: Long?,
) {
    companion object {
        fun entry(gameId: Long) = PendingTarget(KIND_ENTRY, gameId.toString(), null, gameId)

        fun list(id: String) = PendingTarget(KIND_LIST, id, id, null)

        fun item(
            listId: String,
            gameId: Long,
        ) = PendingTarget(KIND_LIST_ITEM, "$listId/$gameId", listId, gameId)
    }
}
