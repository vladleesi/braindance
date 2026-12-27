// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibrarySort
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** An opaque position in a sorted page: the sort key of the last row and its game ID. */
@OptIn(ExperimentalEncodingApi::class)
internal object PageCursor {
    private const val CURSOR_PARTS = 4
    private const val LAST_PART = 3

    class Position(
        val sortNum: Long,
        val sortText: String?,
        val gameId: Long,
    )

    fun encode(
        sort: LibrarySort,
        sortNum: Long,
        sortText: String?,
        gameId: Long,
    ): String = Base64.UrlSafe.encode("${sort.name}|$sortNum|$gameId|${sortText.orEmpty()}".encodeToByteArray())

    /** The position, or null for a cursor that is not one of ours or belongs to another sort. */
    fun decode(
        cursor: String,
        sort: LibrarySort,
    ): Position? =
        try {
            val parts =
                Base64.UrlSafe
                    .decode(cursor)
                    .decodeToString()
                    .split('|', limit = 4)
            if (parts.size == CURSOR_PARTS && parts[0] == sort.name) {
                Position(parts[1].toLong(), parts[LAST_PART].takeIf { sort != LibrarySort.Added }, parts[2].toLong())
            } else {
                null
            }
        } catch (error: IllegalArgumentException) {
            null
        }
}
