// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A page of a list's games. [list] is set on the first page only. */
@Serializable
data class ListGamesPage(
    val list: LibraryList? = null,
    val items: List<ListGame>,
    val total: Long,
    @SerialName("next_cursor") val nextCursor: String? = null,
)
