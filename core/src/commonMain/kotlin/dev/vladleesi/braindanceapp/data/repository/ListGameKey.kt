// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** One game on one list: the key of the date a list row shows. */
data class ListGameKey(
    val listId: String,
    val gameId: Long,
)
