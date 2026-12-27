// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Changes after a change number across entries, lists, and games on lists, with the summaries of their games. */
@Serializable
data class LibraryChanges(
    val entries: List<LibraryEntry>,
    val lists: List<LibraryList>,
    @SerialName("list_items") val listItems: List<ListItem>,
    val games: List<LibraryGame>,
    val cursor: String,
    @SerialName("has_more") val hasMore: Boolean,
)
